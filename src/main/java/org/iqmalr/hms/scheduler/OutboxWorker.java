package org.iqmalr.hms.scheduler;

import org.iqmalr.hms.client.SatusehatClient;
import org.iqmalr.hms.exception.SatusehatException;
import lombok.extern.slf4j.Slf4j;
import org.iqmalr.hms.service.CryptoService;
import org.iqmalr.hms.client.SatusehatClient.Credentials;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Component
public class OutboxWorker {
    private record ClaimedEvent(UUID id, UUID facilityId, UUID encounterId, int attempts) {
    }

    private record DiagnosisRow(UUID id, String code, String description, String satusehatId) {
    }

    private record Measurement(UUID vitalSignId, String code, String display, BigDecimal value, String unit, String unitCode,
                               Instant takenAt) {
    }

    private record ProcedureRow(UUID id, String code, String name) {
    }

    private record AllergyRow(UUID id, String code, String display, String category, Instant recordedAt) {
    }

    private record MedicationRow(UUID itemId, UUID prescriptionId, UUID medicineId, String kfaCode, String name, String unit, String instructions,
                                 int prescribedQuantity, int dispensedQuantity, Instant prescribedAt, Instant dispensedAt,
                                 String requestId, String dispenseId, String form, List<Ingredient> ingredients) {
        boolean compound() {
            return !ingredients.isEmpty();
        }

        boolean dispensable() {
            return compound() ? ingredients.stream().allMatch(ingredient -> ingredient.kfaCode().startsWith("93")) : kfaCode.startsWith("93");
        }
    }

    private record Ingredient(String kfaCode, String name, String unit, int quantity) {
    }

    private record Timeline(Instant arrived, Instant inProgress, Instant consultationEnded, Instant finished) {
    }

    private static final DateTimeFormatter FHIR_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx").withZone(ZoneOffset.UTC);
    private static final String KFA_SYSTEM = "http://sys-ids.kemkes.go.id/kfa";
    private static final String DRUG_FORM_SYSTEM = "http://terminology.hl7.org/CodeSystem/v3-orderableDrugForm";
    private static final Map<String, String> DRUG_FORMS = Map.of("tablet", "TAB", "capsule", "CAP", "kapsul", "CAP");
    private static final Duration LEASE = Duration.ofMinutes(5);
    private static final Duration MAX_BACKOFF = Duration.ofHours(1);
    private static final int BATCH_SIZE = 10;
    private static final int ERROR_LIMIT = 4000;

    private final JdbcTemplate jdbc;
    private final SatusehatClient client;
    private final CryptoService crypto;
    private final int maxAttempts;
    private final Duration backoffBase;

    public OutboxWorker(JdbcTemplate jdbc, SatusehatClient client, CryptoService crypto,
                        @Value("${iqmalrhms.satusehat.max-attempts:8}") int maxAttempts,
                        @Value("${iqmalrhms.satusehat.backoff-base-ms:30000}") long backoffBaseMillis) {
        this.jdbc = jdbc;
        this.client = client;
        this.crypto = crypto;
        this.maxAttempts = maxAttempts;
        this.backoffBase = Duration.ofMillis(backoffBaseMillis);
    }

    @Scheduled(fixedDelayString = "${iqmalrhms.satusehat.poll-interval-ms:5000}")
    public void poll() {
        for (ClaimedEvent event : claim()) {
            try {
                send(event);
                jdbc.update("UPDATE t_outbox_event SET status = 'SENT', last_error = NULL, updated_at = now() WHERE id = ?", event.id());
            } catch (SatusehatException e) {
                fail(event, e.isRetryable(), e.getMessage());
            } catch (RuntimeException e) {
                log.error("Outbox event {} failed unexpectedly", event.id(), e);
                fail(event, true, e.toString());
            }
        }
    }

    private List<ClaimedEvent> claim() {
        return jdbc.query("""
                        UPDATE t_outbox_event SET next_attempt_at = now() + make_interval(secs => ?), updated_at = now()
                        WHERE id IN (
                            SELECT id FROM t_outbox_event
                            WHERE status IN ('PENDING', 'FAILED') AND next_attempt_at <= now()
                            ORDER BY created_at
                            LIMIT ?
                            FOR UPDATE SKIP LOCKED)
                        RETURNING id, facility_id, aggregate_id, attempts""",
                (row, index) -> new ClaimedEvent(row.getObject("id", UUID.class), row.getObject("facility_id", UUID.class),
                        row.getObject("aggregate_id", UUID.class), row.getInt("attempts")),
                (double) LEASE.toSeconds(), BATCH_SIZE);
    }

    private void fail(ClaimedEvent event, boolean retryable, String error) {
        int attempts = event.attempts() + 1;
        boolean dead = !retryable || attempts >= maxAttempts;
        Duration backoff = backoffBase.multipliedBy(1L << Math.min(attempts - 1, 20));
        if (backoff.compareTo(MAX_BACKOFF) > 0) {
            backoff = MAX_BACKOFF;
        }
        String message = error == null ? "Unknown error" : error.substring(0, Math.min(error.length(), ERROR_LIMIT));
        jdbc.update("""
                        UPDATE t_outbox_event
                        SET status = ?, attempts = ?, last_error = ?, next_attempt_at = now() + make_interval(secs => ?), updated_at = now()
                        WHERE id = ?""",
                dead ? "DEAD" : "FAILED", attempts, message, (double) backoff.toSeconds(), event.id());
    }

    private void send(ClaimedEvent event) {
        Map<String, Object> row = jdbc.queryForMap("""
                SELECT e.satusehat_id AS encounter_satusehat_id,
                       p.id AS patient_id, p.full_name, p.nik_encrypted, p.ihs_number,
                       pr.name AS practitioner_name, pr.satusehat_practitioner_id,
                       d.name AS department_name, d.satusehat_location_id,
                       f.satusehat_organization_id, f.satusehat_client_id, f.satusehat_client_secret_encrypted
                FROM t_encounter e
                JOIN m_patient p ON p.id = e.patient_id
                JOIN m_practitioner pr ON pr.id = e.practitioner_id
                JOIN m_department d ON d.id = e.department_id
                JOIN m_facility f ON f.id = e.facility_id
                WHERE e.id = ?""", event.encounterId());

        String organizationId = required(row, "satusehat_organization_id", "The facility has no SATUSEHAT organization ID");
        Credentials credentials = new Credentials(event.facilityId(),
                required(row, "satusehat_client_id", "The facility has no SATUSEHAT client ID"),
                crypto.decrypt(required(row, "satusehat_client_secret_encrypted", "The facility has no SATUSEHAT client secret")));
        String practitionerId = required(row, "satusehat_practitioner_id", "The practitioner has no SATUSEHAT practitioner ID");
        String locationId = required(row, "satusehat_location_id", "The department has no SATUSEHAT location ID");
        String patientName = (String) row.get("full_name");

        String ihsNumber = (String) row.get("ihs_number");
        if (ihsNumber == null) {
            String nik = crypto.decrypt(required(row, "nik_encrypted", "The patient has no NIK, so no IHS number can be looked up"));
            ihsNumber = client.findIhsNumberByNik(credentials, nik);
            if (ihsNumber == null) {
                throw SatusehatException.permanent("SATUSEHAT has no patient for this NIK");
            }
            jdbc.update("UPDATE m_patient SET ihs_number = ? WHERE id = ?", ihsNumber, row.get("patient_id"));
        }

        Timeline timeline = timeline(event.encounterId());
        Map<String, Object> encounter = encounterResource(event.encounterId(), organizationId, ihsNumber, patientName,
                practitionerId, (String) row.get("practitioner_name"), locationId, (String) row.get("department_name"), timeline);

        String encounterSatusehatId = (String) row.get("encounter_satusehat_id");
        if (encounterSatusehatId == null) {
            encounterSatusehatId = client.create(credentials, "Encounter", encounter);
            jdbc.update("UPDATE t_encounter SET satusehat_id = ? WHERE id = ?", encounterSatusehatId, event.encounterId());
        }

        List<Map<String, Object>> diagnosisReferences = new ArrayList<>();
        int rank = 1;
        for (DiagnosisRow diagnosis : diagnoses(event.encounterId())) {
            String conditionId = diagnosis.satusehatId();
            if (conditionId == null) {
                conditionId = client.create(credentials, "Condition",
                        conditionResource(diagnosis, ihsNumber, patientName, encounterSatusehatId));
                jdbc.update("UPDATE t_diagnosis SET satusehat_id = ? WHERE id = ?", conditionId, diagnosis.id());
            }
            diagnosisReferences.add(Map.of(
                    "condition", Map.of("reference", "Condition/" + conditionId, "display", diagnosis.description()),
                    "use", coding("http://terminology.hl7.org/CodeSystem/diagnosis-role", "DD", "Discharge diagnosis"),
                    "rank", rank++));
        }

        for (Measurement measurement : unsentMeasurements(event.encounterId())) {
            String observationId = client.create(credentials, "Observation", observationResource(measurement, ihsNumber, patientName,
                    practitionerId, encounterSatusehatId));
            jdbc.update("INSERT INTO t_vital_sign_observation (vital_sign_id, loinc_code, satusehat_id) VALUES (?, ?, ?)",
                    measurement.vitalSignId(), measurement.code(), observationId);
        }

        for (ProcedureRow procedure : unsentProcedures(event.encounterId())) {
            String procedureId = client.create(credentials, "Procedure", procedureResource(procedure, ihsNumber, patientName,
                    practitionerId, encounterSatusehatId, timeline));
            jdbc.update("UPDATE t_procedure SET satusehat_id = ? WHERE id = ?", procedureId, procedure.id());
        }

        for (AllergyRow allergy : unsentAllergies((UUID) row.get("patient_id"))) {
            String allergyId = client.create(credentials, "AllergyIntolerance", allergyResource(allergy, ihsNumber, patientName,
                    practitionerId, encounterSatusehatId));
            jdbc.update("UPDATE m_patient_allergy SET satusehat_id = ? WHERE id = ?", allergyId, allergy.id());
        }

        List<MedicationRow> prescribed = new ArrayList<>(medications(event.encounterId()));
        prescribed.addAll(compounds(event.encounterId()));
        for (MedicationRow medication : prescribed) {
            String requestId = medication.requestId();
            if (requestId == null) {
                requestId = client.create(credentials, "MedicationRequest", medicationRequestResource(medication, organizationId,
                        ihsNumber, patientName, practitionerId, encounterSatusehatId));
                jdbc.update("UPDATE t_prescription_item SET satusehat_request_id = ? WHERE id = ?", requestId, medication.itemId());
            }
            if (medication.dispenseId() == null && medication.dispensedQuantity() > 0 && medication.dispensable()) {
                String dispenseId = client.create(credentials, "MedicationDispense", medicationDispenseResource(medication,
                        organizationId, ihsNumber, patientName, encounterSatusehatId, requestId));
                jdbc.update("UPDATE t_prescription_item SET satusehat_dispense_id = ? WHERE id = ?", dispenseId, medication.itemId());
            }
        }

        client.update(credentials, "Encounter", encounterSatusehatId,
                finished(encounter, encounterSatusehatId, timeline, diagnosisReferences));
    }

    private static String required(Map<String, Object> row, String column, String reasonWhenMissing) {
        Object value = row.get(column);
        if (value == null || value.toString().isBlank()) {
            throw SatusehatException.permanent(reasonWhenMissing);
        }
        return value.toString();
    }

    private List<DiagnosisRow> diagnoses(UUID encounterId) {
        return jdbc.query("""
                        SELECT dg.id, dg.icd10_code, i.description, dg.satusehat_id
                        FROM t_diagnosis dg
                        JOIN t_clinical_note n ON n.id = dg.note_id
                        JOIN m_icd10 i ON i.code = dg.icd10_code
                        WHERE n.encounter_id = ?
                        ORDER BY dg.is_primary DESC, dg.icd10_code""",
                (row, index) -> new DiagnosisRow(row.getObject("id", UUID.class), row.getString("icd10_code"),
                        row.getString("description"), row.getString("satusehat_id")),
                encounterId);
    }

    private List<Measurement> unsentMeasurements(UUID encounterId) {
        return jdbc.query("""
                        SELECT v.id, v.created_at, m.code, m.display, m.value, m.unit, m.unit_code
                        FROM t_vital_sign v
                        CROSS JOIN LATERAL (VALUES
                            ('8867-4', 'Heart rate', v.heart_rate::numeric, 'beats/min', '/min'),
                            ('9279-1', 'Respiratory rate', v.respiratory_rate::numeric, 'breaths/min', '/min'),
                            ('8480-6', 'Systolic blood pressure', v.systolic::numeric, 'mm[Hg]', 'mm[Hg]'),
                            ('8462-4', 'Diastolic blood pressure', v.diastolic::numeric, 'mm[Hg]', 'mm[Hg]'),
                            ('8310-5', 'Body temperature', v.temperature, 'C', 'Cel'),
                            ('8302-2', 'Body height', v.height, 'cm', 'cm'),
                            ('29463-7', 'Body weight', v.weight, 'kg', 'kg')
                        ) AS m (code, display, value, unit, unit_code)
                        WHERE v.encounter_id = ? AND m.value IS NOT NULL
                          AND NOT EXISTS (SELECT 1 FROM t_vital_sign_observation o WHERE o.vital_sign_id = v.id AND o.loinc_code = m.code)
                        ORDER BY v.created_at, m.code""",
                (row, index) -> new Measurement(row.getObject("id", UUID.class), row.getString("code"), row.getString("display"),
                        row.getBigDecimal("value"), row.getString("unit"), row.getString("unit_code"),
                        row.getObject("created_at", OffsetDateTime.class).toInstant()),
                encounterId);
    }

    private List<ProcedureRow> unsentProcedures(UUID encounterId) {
        return jdbc.query("""
                        SELECT pc.id, s.icd9_code, s.name
                        FROM t_procedure pc
                        JOIN t_clinical_note n ON n.id = pc.note_id
                        JOIN m_service s ON s.id = pc.service_id
                        WHERE n.encounter_id = ? AND pc.satusehat_id IS NULL AND btrim(s.icd9_code) <> ''
                        ORDER BY s.icd9_code""",
                (row, index) -> new ProcedureRow(row.getObject("id", UUID.class), row.getString("icd9_code"), row.getString("name")),
                encounterId);
    }

    private List<AllergyRow> unsentAllergies(UUID patientId) {
        return jdbc.query("""
                        SELECT a.id, a.snomed_code, COALESCE(a.substance_text, m.name, a.snomed_code) AS display, a.category, a.created_at
                        FROM m_patient_allergy a
                        LEFT JOIN m_medicine m ON m.id = a.medicine_id
                        WHERE a.patient_id = ? AND a.satusehat_id IS NULL AND a.snomed_code IS NOT NULL
                        ORDER BY a.created_at""",
                (row, index) -> new AllergyRow(row.getObject("id", UUID.class), row.getString("snomed_code"), row.getString("display"),
                        row.getString("category"), row.getObject("created_at", OffsetDateTime.class).toInstant()),
                patientId);
    }

    private List<MedicationRow> medications(UUID encounterId) {
        return jdbc.query("""
                        SELECT i.id, p.id AS prescription_id, m.id AS medicine_id, m.kfa_code, m.name, m.unit, i.instructions, i.quantity,
                               (SELECT COALESCE(sum(d.quantity), 0) FROM t_dispense_item d WHERE d.prescription_item_id = i.id) AS dispensed,
                               p.created_at, p.dispensed_at, i.satusehat_request_id, i.satusehat_dispense_id
                        FROM t_prescription p
                        JOIN t_prescription_item i ON i.prescription_id = p.id
                        JOIN m_medicine m ON m.id = i.medicine_id
                        WHERE p.encounter_id = ? AND i.compound_group IS NULL AND m.kfa_code ~ '^9[23][0-9]{6}$'
                        ORDER BY i.created_at, i.id""",
                (row, index) -> {
                    OffsetDateTime dispensedAt = row.getObject("dispensed_at", OffsetDateTime.class);
                    return new MedicationRow(row.getObject("id", UUID.class), row.getObject("prescription_id", UUID.class),
                            row.getObject("medicine_id", UUID.class), row.getString("kfa_code"), row.getString("name"), row.getString("unit"), row.getString("instructions"),
                            row.getInt("quantity"), row.getInt("dispensed"),
                            row.getObject("created_at", OffsetDateTime.class).toInstant(),
                            dispensedAt == null ? null : dispensedAt.toInstant(),
                            row.getString("satusehat_request_id"), row.getString("satusehat_dispense_id"), null, List.of());
                }, encounterId);
    }

    private List<MedicationRow> compounds(UUID encounterId) {
        Map<String, List<Map<String, Object>>> groups = jdbc.queryForList("""
                        SELECT i.id, i.prescription_id, i.compound_group, i.compound_quantity, i.compound_form, i.instructions, i.quantity,
                               m.kfa_code, m.name, m.unit, p.created_at, p.dispensed_at, i.satusehat_request_id, i.satusehat_dispense_id
                        FROM t_prescription p
                        JOIN t_prescription_item i ON i.prescription_id = p.id
                        JOIN m_medicine m ON m.id = i.medicine_id
                        WHERE p.encounter_id = ? AND i.compound_quantity IS NOT NULL
                        ORDER BY i.compound_group, i.created_at, i.id""", encounterId).stream()
                .collect(Collectors.groupingBy(row -> (String) row.get("compound_group"), LinkedHashMap::new, Collectors.toList()));
        return groups.entrySet().stream()
                .filter(group -> group.getValue().stream().allMatch(row -> String.valueOf(row.get("kfa_code")).matches("9[23][0-9]{6}")))
                .map(group -> compound(group.getKey(), group.getValue()))
                .toList();
    }

    private static MedicationRow compound(String group, List<Map<String, Object>> rows) {
        Map<String, Object> first = rows.getFirst();
        int quantity = (Integer) first.get("compound_quantity");
        Timestamp dispensedAt = (Timestamp) first.get("dispensed_at");
        List<Ingredient> ingredients = rows.stream()
                .map(row -> new Ingredient((String) row.get("kfa_code"), (String) row.get("name"), (String) row.get("unit"),
                        (Integer) row.get("quantity")))
                .toList();
        return new MedicationRow((UUID) first.get("id"), (UUID) first.get("prescription_id"), (UUID) first.get("id"), null, "Compound " + group,
                (String) first.get("compound_form"), (String) first.get("instructions"), quantity, dispensedAt == null ? 0 : quantity,
                ((Timestamp) first.get("created_at")).toInstant(), dispensedAt == null ? null : dispensedAt.toInstant(),
                (String) first.get("satusehat_request_id"), (String) first.get("satusehat_dispense_id"),
                (String) first.get("compound_form"), ingredients);
    }

    private Timeline timeline(UUID encounterId) {
        Map<String, Instant> enteredAt = new LinkedHashMap<>();
        jdbc.query("SELECT to_status, created_at FROM t_encounter_status_history WHERE encounter_id = ? ORDER BY created_at",
                row -> {
                    enteredAt.putIfAbsent(row.getString("to_status"), row.getObject("created_at", OffsetDateTime.class).toInstant());
                }, encounterId);
        Instant finished = enteredAt.getOrDefault("COMPLETED", Instant.now());
        Instant arrived = enteredAt.getOrDefault("WAITING", enteredAt.getOrDefault("REGISTERED", finished));
        Instant inProgress = enteredAt.getOrDefault("IN_CONSULTATION", arrived);
        Instant consultationEnded = enteredAt.getOrDefault("PHARMACY", enteredAt.getOrDefault("BILLING", finished));
        return new Timeline(arrived, inProgress, consultationEnded, finished);
    }

    private static Map<String, Object> encounterResource(UUID encounterId, String organizationId, String ihsNumber, String patientName,
                                                         String practitionerId, String practitionerName,
                                                         String locationId, String departmentName, Timeline timeline) {
        Map<String, Object> resource = new LinkedHashMap<>();
        resource.put("resourceType", "Encounter");
        resource.put("identifier", List.of(Map.of(
                "system", "http://sys-ids.kemkes.go.id/encounter/" + organizationId,
                "value", encounterId.toString())));
        resource.put("status", "arrived");
        resource.put("class", Map.of("system", "http://terminology.hl7.org/CodeSystem/v3-ActCode", "code", "AMB", "display", "ambulatory"));
        resource.put("subject", Map.of("reference", "Patient/" + ihsNumber, "display", patientName));
        resource.put("participant", List.of(Map.of(
                "type", List.of(coding("http://terminology.hl7.org/CodeSystem/v3-ParticipationType", "ATND", "attender")),
                "individual", Map.of("reference", "Practitioner/" + practitionerId, "display", practitionerName))));
        resource.put("period", Map.of("start", FHIR_TIME.format(timeline.arrived())));
        resource.put("location", List.of(Map.of(
                "location", Map.of("reference", "Location/" + locationId, "display", departmentName),
                "period", Map.of("start", FHIR_TIME.format(timeline.arrived())))));
        resource.put("statusHistory", List.of(Map.of("status", "arrived", "period", Map.of("start", FHIR_TIME.format(timeline.arrived())))));
        resource.put("serviceProvider", Map.of("reference", "Organization/" + organizationId));
        return resource;
    }

    private static Map<String, Object> finished(Map<String, Object> arrived, String satusehatId, Timeline timeline,
                                                List<Map<String, Object>> diagnosisReferences) {
        Map<String, Object> resource = new LinkedHashMap<>(arrived);
        resource.put("id", satusehatId);
        resource.put("status", "finished");
        resource.put("period", period(timeline.arrived(), timeline.finished()));
        resource.put("statusHistory", List.of(
                Map.of("status", "arrived", "period", period(timeline.arrived(), timeline.inProgress())),
                Map.of("status", "in-progress", "period", period(timeline.inProgress(), timeline.consultationEnded())),
                Map.of("status", "finished", "period", period(timeline.consultationEnded(), timeline.finished()))));
        resource.put("diagnosis", diagnosisReferences);
        resource.put("hospitalization", Map.of("dischargeDisposition",
                coding("http://terminology.hl7.org/CodeSystem/discharge-disposition", "home", "Home")));
        return resource;
    }

    private static Map<String, Object> conditionResource(DiagnosisRow diagnosis, String ihsNumber, String patientName, String encounterSatusehatId) {
        Map<String, Object> resource = new LinkedHashMap<>();
        resource.put("resourceType", "Condition");
        resource.put("clinicalStatus", coding("http://terminology.hl7.org/CodeSystem/condition-clinical", "active", "Active"));
        resource.put("category", List.of(coding("http://terminology.hl7.org/CodeSystem/condition-category", "encounter-diagnosis", "Encounter Diagnosis")));
        resource.put("code", coding("http://hl7.org/fhir/sid/icd-10", diagnosis.code(), diagnosis.description()));
        resource.put("subject", Map.of("reference", "Patient/" + ihsNumber, "display", patientName));
        resource.put("encounter", Map.of("reference", "Encounter/" + encounterSatusehatId));
        return resource;
    }

    private static Map<String, Object> observationResource(Measurement measurement, String ihsNumber, String patientName,
                                                           String practitionerId, String encounterSatusehatId) {
        Map<String, Object> resource = new LinkedHashMap<>();
        resource.put("resourceType", "Observation");
        resource.put("status", "final");
        resource.put("category", List.of(coding("http://terminology.hl7.org/CodeSystem/observation-category", "vital-signs", "Vital Signs")));
        resource.put("code", coding("http://loinc.org", measurement.code(), measurement.display()));
        resource.put("subject", Map.of("reference", "Patient/" + ihsNumber, "display", patientName));
        resource.put("performer", List.of(Map.of("reference", "Practitioner/" + practitionerId)));
        resource.put("encounter", Map.of("reference", "Encounter/" + encounterSatusehatId));
        resource.put("effectiveDateTime", FHIR_TIME.format(measurement.takenAt()));
        resource.put("issued", FHIR_TIME.format(measurement.takenAt()));
        resource.put("valueQuantity", Map.of("value", measurement.value(), "unit", measurement.unit(),
                "system", "http://unitsofmeasure.org", "code", measurement.unitCode()));
        return resource;
    }

    private static Map<String, Object> procedureResource(ProcedureRow procedure, String ihsNumber, String patientName,
                                                         String practitionerId, String encounterSatusehatId, Timeline timeline) {
        Map<String, Object> resource = new LinkedHashMap<>();
        resource.put("resourceType", "Procedure");
        resource.put("status", "completed");
        resource.put("code", coding("http://hl7.org/fhir/sid/icd-9-cm", procedure.code(), procedure.name()));
        resource.put("subject", Map.of("reference", "Patient/" + ihsNumber, "display", patientName));
        resource.put("encounter", Map.of("reference", "Encounter/" + encounterSatusehatId));
        resource.put("performedPeriod", period(timeline.inProgress(), timeline.consultationEnded()));
        resource.put("performer", List.of(Map.of("actor", Map.of("reference", "Practitioner/" + practitionerId))));
        return resource;
    }

    private static Map<String, Object> allergyResource(AllergyRow allergy, String ihsNumber, String patientName,
                                                       String practitionerId, String encounterSatusehatId) {
        Map<String, Object> resource = new LinkedHashMap<>();
        resource.put("resourceType", "AllergyIntolerance");
        resource.put("clinicalStatus", coding("http://terminology.hl7.org/CodeSystem/allergyintolerance-clinical", "active", "Active"));
        resource.put("category", List.of(allergy.category().toLowerCase(Locale.ROOT)));
        resource.put("code", coding("http://snomed.info/sct", allergy.code(), allergy.display()));
        resource.put("patient", Map.of("reference", "Patient/" + ihsNumber, "display", patientName));
        resource.put("encounter", Map.of("reference", "Encounter/" + encounterSatusehatId));
        resource.put("recordedDate", FHIR_TIME.format(allergy.recordedAt()));
        resource.put("recorder", Map.of("reference", "Practitioner/" + practitionerId));
        return resource;
    }

    private static Map<String, Object> medicationRequestResource(MedicationRow medication, String organizationId, String ihsNumber,
                                                                 String patientName, String practitionerId, String encounterSatusehatId) {
        Map<String, Object> resource = medicationResource("MedicationRequest", medication, organizationId);
        resource.put("status", "completed");
        resource.put("intent", "order");
        resource.put("subject", Map.of("reference", "Patient/" + ihsNumber, "display", patientName));
        resource.put("encounter", Map.of("reference", "Encounter/" + encounterSatusehatId));
        resource.put("authoredOn", FHIR_TIME.format(medication.prescribedAt()));
        resource.put("requester", Map.of("reference", "Practitioner/" + practitionerId));
        dosage(resource, medication);
        resource.put("dispenseRequest", Map.of(
                "quantity", quantity(medication, medication.prescribedQuantity()),
                "performer", Map.of("reference", "Organization/" + organizationId)));
        resource.put("substitution", Map.of("allowedBoolean", false));
        return resource;
    }

    private static Map<String, Object> medicationDispenseResource(MedicationRow medication, String organizationId, String ihsNumber,
                                                                  String patientName, String encounterSatusehatId, String requestId) {
        Map<String, Object> resource = medicationResource("MedicationDispense", medication, organizationId);
        resource.put("status", "completed");
        resource.put("subject", Map.of("reference", "Patient/" + ihsNumber, "display", patientName));
        resource.put("context", Map.of("reference", "Encounter/" + encounterSatusehatId));
        resource.put("performer", List.of(Map.of("actor", Map.of("reference", "Organization/" + organizationId))));
        resource.put("authorizingPrescription", List.of(Map.of("reference", "MedicationRequest/" + requestId)));
        resource.put("quantity", quantity(medication, medication.dispensedQuantity()));
        resource.put("whenHandedOver", FHIR_TIME.format(medication.dispensedAt()));
        dosage(resource, medication);
        resource.put("substitution", Map.of("wasSubstituted", false));
        return resource;
    }

    private static Map<String, Object> medicationResource(String resourceType, MedicationRow medication, String organizationId) {
        Map<String, Object> contained = new LinkedHashMap<>();
        contained.put("resourceType", "Medication");
        contained.put("id", medication.itemId().toString());
        contained.put("extension", List.of(Map.of(
                "url", "https://fhir.kemkes.go.id/r4/StructureDefinition/MedicationType",
                "valueCodeableConcept", coding("http://terminology.kemkes.go.id/CodeSystem/medication-type",
                        medication.compound() ? "EP" : "NC", medication.compound() ? "Divide into equal parts" : "Non-compound"))));
        contained.put("identifier", List.of(Map.of("system", "http://sys-ids.kemkes.go.id/medication/" + organizationId, "use", "official",
                "value", medication.medicineId().toString())));
        if (medication.compound()) {
            contained.put("ingredient", medication.ingredients().stream().map(ingredient -> ingredient(ingredient, medication)).toList());
        } else {
            contained.put("code", coding(KFA_SYSTEM, medication.kfaCode(), medication.name()));
        }
        Map<String, Object> resource = new LinkedHashMap<>();
        resource.put("resourceType", resourceType);
        resource.put("contained", List.of(contained));
        resource.put("identifier", List.of(
                Map.of("system", "http://sys-ids.kemkes.go.id/prescription/" + organizationId, "use", "official",
                        "value", medication.prescriptionId().toString()),
                Map.of("system", "http://sys-ids.kemkes.go.id/prescription-item/" + organizationId, "use", "official",
                        "value", medication.itemId().toString())));
        resource.put("medicationReference", Map.of("reference", "#" + medication.itemId(), "display", medication.name()));
        return resource;
    }

    private static void dosage(Map<String, Object> resource, MedicationRow medication) {
        if (medication.instructions() != null && !medication.instructions().isBlank()) {
            resource.put("dosageInstruction", List.of(Map.of("sequence", 1, "text", medication.instructions())));
        }
    }

    private static Map<String, Object> ingredient(Ingredient ingredient, MedicationRow medication) {
        return Map.of(
                "itemCodeableConcept", coding(KFA_SYSTEM, ingredient.kfaCode(), ingredient.name()),
                "isActive", true,
                "strength", Map.of(
                        "numerator", Map.of("value", ingredient.quantity(), "unit", ingredient.unit()),
                        "denominator", Map.of("value", medication.prescribedQuantity(), "system", DRUG_FORM_SYSTEM, "code", medication.form())));
    }

    private static Map<String, Object> quantity(MedicationRow medication, int value) {
        String form = medication.compound() ? medication.form() : DRUG_FORMS.get(medication.unit().toLowerCase(Locale.ROOT));
        return form == null
                ? Map.of("value", value, "unit", medication.unit(), "system", "http://unitsofmeasure.org",
                "code", "{" + medication.unit().replaceAll("\\s+", "_") + "}")
                : Map.of("value", value, "unit", form, "system", DRUG_FORM_SYSTEM, "code", form);
    }

    private static Map<String, Object> coding(String system, String code, String display) {
        return Map.of("coding", List.of(Map.of("system", system, "code", code, "display", display)));
    }

    private static Map<String, Object> period(Instant start, Instant end) {
        return Map.of("start", FHIR_TIME.format(start), "end", FHIR_TIME.format(end));
    }
}
