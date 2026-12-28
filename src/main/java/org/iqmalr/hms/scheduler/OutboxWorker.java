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
import java.util.function.Supplier;
import java.util.stream.Collectors;

@Slf4j
@Component
public class OutboxWorker {
    private record ClaimedEvent(UUID id, UUID facilityId, UUID encounterId, int attempts, OffsetDateTime leasedUntil) {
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

    private record BedStay(String locationId, String name, String careClass, Instant from, Instant to) {
    }

    private record DoseRow(UUID id, UUID orderId, int quantity, Instant givenAt) {
    }

    private record LabRow(UUID id, String loinc, String name, String specimen, String specimenCode, String result,
                          Instant orderedAt, Instant collectedAt, Instant resultedAt, Instant validatedAt) {
    }

    private record RadiologyRow(UUID id, String accessionNumber, String loinc, String name, Instant orderedAt) {
    }

    private record Subject(String ihsNumber, String patientName, String practitionerId, String organizationId, String encounterId) {
        Map<String, Object> patient() {
            return Map.of("reference", "Patient/" + ihsNumber, "display", patientName);
        }

        Map<String, Object> encounter() {
            return Map.of("reference", "Encounter/" + encounterId);
        }

        List<Map<String, Object>> organization() {
            return List.of(Map.of("reference", "Organization/" + organizationId));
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
    private static final Map<String, List<String>> CARE_CLASSES = Map.of(
            "VVIP", List.of("vvip", "Kelas VVIP"), "VIP", List.of("vip", "Kelas VIP"),
            "CLASS_1", List.of("1", "Kelas 1"), "CLASS_2", List.of("2", "Kelas 2"), "CLASS_3", List.of("3", "Kelas 3"));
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
                jdbc.update("UPDATE t_outbox_event SET status = 'SENT', last_error = NULL, updated_at = now() WHERE id = ? AND next_attempt_at = ?",
                        event.id(), event.leasedUntil());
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
                        RETURNING id, facility_id, aggregate_id, attempts, next_attempt_at""",
                (row, index) -> new ClaimedEvent(row.getObject("id", UUID.class), row.getObject("facility_id", UUID.class),
                        row.getObject("aggregate_id", UUID.class), row.getInt("attempts"),
                        row.getObject("next_attempt_at", OffsetDateTime.class)),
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
                SELECT e.satusehat_id AS encounter_satusehat_id, e.type AS encounter_type,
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
        boolean inpatient = "IMP".equals(row.get("encounter_type"));
        String locationId = inpatient ? null : required(row, "satusehat_location_id", "The department has no SATUSEHAT location ID");
        List<BedStay> stays = inpatient ? bedStays(event.encounterId()) : List.of();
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
        if (inpatient) {
            admitted(encounter, stays);
        }
        if ("EMER".equals(row.get("encounter_type"))) {
            encounter.put("class", Map.of("system", "http://terminology.hl7.org/CodeSystem/v3-ActCode", "code", "EMER", "display", "emergency"));
        }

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

        Subject subject = new Subject(ihsNumber, patientName, practitionerId, organizationId, encounterSatusehatId);
        sendInpatientMedication(credentials, subject, event.encounterId());
        sendLaboratory(credentials, subject, event.encounterId());
        sendRadiology(credentials, subject, event.encounterId());

        client.update(credentials, "Encounter", encounterSatusehatId, inpatient
                ? discharged(encounter, encounterSatusehatId, stays, timeline, diagnosisReferences)
                : finished(encounter, encounterSatusehatId, timeline, diagnosisReferences));
    }

    private String sendOnce(Credentials credentials, UUID sourceId, String type, Supplier<Map<String, Object>> resource) {
        List<String> sent = jdbc.queryForList("SELECT satusehat_id FROM t_satusehat_resource WHERE source_id = ? AND resource_type = ?",
                String.class, sourceId, type);
        if (!sent.isEmpty()) {
            return sent.getFirst();
        }
        String id = client.create(credentials, type, resource.get());
        jdbc.update("INSERT INTO t_satusehat_resource (source_id, resource_type, satusehat_id) VALUES (?, ?, ?)", sourceId, type, id);
        return id;
    }

    private List<BedStay> bedStays(UUID encounterId) {
        return jdbc.query("""
                        SELECT b.satusehat_location_id, r.name || ', bed ' || b.code AS name, r.care_class, a.assigned_at, a.released_at
                        FROM t_bed_assignment a
                        JOIN m_bed b ON b.id = a.bed_id
                        JOIN m_room r ON r.id = b.room_id
                        WHERE a.encounter_id = ?
                        ORDER BY a.assigned_at""",
                (row, index) -> {
                    String locationId = row.getString("satusehat_location_id");
                    if (locationId == null || locationId.isBlank()) {
                        throw SatusehatException.permanent("The bed " + row.getString("name") + " has no SATUSEHAT location ID");
                    }
                    return new BedStay(locationId, row.getString("name"), row.getString("care_class"),
                            row.getObject("assigned_at", OffsetDateTime.class).toInstant(),
                            row.getObject("released_at", OffsetDateTime.class).toInstant());
                }, encounterId);
    }

    private static void admitted(Map<String, Object> resource, List<BedStay> stays) {
        Instant admittedAt = stays.getFirst().from();
        resource.put("status", "in-progress");
        resource.put("class", Map.of("system", "http://terminology.hl7.org/CodeSystem/v3-ActCode", "code", "IMP", "display", "inpatient encounter"));
        resource.put("period", Map.of("start", FHIR_TIME.format(admittedAt)));
        resource.put("statusHistory", List.of(Map.of("status", "in-progress", "period", Map.of("start", FHIR_TIME.format(admittedAt)))));
        resource.put("location", stays.stream().map(OutboxWorker::location).toList());
    }

    private static Map<String, Object> location(BedStay stay) {
        Map<String, Object> location = new LinkedHashMap<>();
        location.put("location", Map.of("reference", "Location/" + stay.locationId(), "display", stay.name()));
        location.put("period", period(stay.from(), stay.to()));
        List<String> careClass = CARE_CLASSES.get(stay.careClass());
        if (careClass != null) {
            location.put("extension", List.of(Map.of(
                    "url", "https://fhir.kemkes.go.id/r4/StructureDefinition/ServiceClass",
                    "extension", List.of(Map.of("url", "value", "valueCodeableConcept", coding(
                            "http://terminology.kemkes.go.id/CodeSystem/locationServiceClass-Inpatient",
                            careClass.getFirst(), careClass.getLast()))))));
        }
        return location;
    }

    private static Map<String, Object> discharged(Map<String, Object> admitted, String satusehatId, List<BedStay> stays,
                                                  Timeline timeline, List<Map<String, Object>> diagnosisReferences) {
        Instant admittedAt = stays.getFirst().from();
        Instant dischargedAt = stays.getLast().to();
        Map<String, Object> resource = new LinkedHashMap<>(admitted);
        resource.put("id", satusehatId);
        resource.put("status", "finished");
        resource.put("period", period(admittedAt, dischargedAt));
        resource.put("statusHistory", List.of(
                Map.of("status", "in-progress", "period", period(admittedAt, dischargedAt)),
                Map.of("status", "finished", "period", period(dischargedAt, timeline.finished()))));
        resource.put("diagnosis", diagnosisReferences);
        return resource;
    }

    private void sendInpatientMedication(Credentials credentials, Subject subject, UUID encounterId) {
        List<MedicationRow> ordered = jdbc.query("""
                        SELECT o.id, m.id AS medicine_id, m.kfa_code, m.name, m.unit, o.instructions, o.quantity, o.created_at
                        FROM t_medication_order o
                        JOIN m_medicine m ON m.id = o.medicine_id
                        WHERE o.encounter_id = ? AND m.kfa_code ~ '^9[23][0-9]{6}$'
                        ORDER BY o.created_at""",
                (row, index) -> new MedicationRow(row.getObject("id", UUID.class), row.getObject("id", UUID.class),
                        row.getObject("medicine_id", UUID.class), row.getString("kfa_code"), row.getString("name"), row.getString("unit"),
                        row.getString("instructions"), row.getInt("quantity"), 0,
                        row.getObject("created_at", OffsetDateTime.class).toInstant(), null, null, null, null, List.of()),
                encounterId);
        for (MedicationRow medication : ordered) {
            String requestId = sendOnce(credentials, medication.itemId(), "MedicationRequest", () -> {
                Map<String, Object> resource = medicationRequestResource(medication, subject.organizationId(), subject.ihsNumber(),
                        subject.patientName(), subject.practitionerId(), subject.encounterId());
                resource.put("category", List.of(inpatientCategory()));
                return resource;
            });
            if (!medication.dispensable()) {
                continue;
            }
            for (DoseRow dose : doses(medication.itemId())) {
                sendOnce(credentials, dose.id(), "MedicationAdministration",
                        () -> administrationResource(medication, dose, subject, requestId));
            }
        }
    }

    private List<DoseRow> doses(UUID orderId) {
        return jdbc.query("SELECT id, quantity, created_at FROM t_medication_administration WHERE order_id = ? ORDER BY created_at",
                (row, index) -> new DoseRow(row.getObject("id", UUID.class), orderId, row.getInt("quantity"),
                        row.getObject("created_at", OffsetDateTime.class).toInstant()),
                orderId);
    }

    private static Map<String, Object> inpatientCategory() {
        return coding("http://terminology.hl7.org/CodeSystem/medicationrequest-category", "inpatient", "Inpatient");
    }

    private static Map<String, Object> administrationResource(MedicationRow medication, DoseRow dose, Subject subject, String requestId) {
        Map<String, Object> resource = medicationResource("MedicationAdministration", medication, subject.organizationId());
        resource.put("identifier", List.of(Map.of("system", "http://sys-ids.kemkes.go.id/medication-administration/" + subject.organizationId(),
                "use", "official", "value", dose.id().toString())));
        resource.put("status", "completed");
        resource.put("category", coding("http://terminology.hl7.org/CodeSystem/medication-admin-category", "inpatient", "Inpatient"));
        resource.put("subject", subject.patient());
        resource.put("context", subject.encounter());
        resource.put("effectivePeriod", period(dose.givenAt(), dose.givenAt()));
        resource.put("request", Map.of("reference", "MedicationRequest/" + requestId));
        resource.put("dosage", Map.of("dose", quantity(medication, dose.quantity())));
        return resource;
    }

    private void sendLaboratory(Credentials credentials, Subject subject, UUID encounterId) {
        List<LabRow> results = jdbc.query("""
                        SELECT o.id, s.loinc_code, s.name, o.specimen, o.specimen_code, o.result,
                               o.created_at, o.performed_at, o.resulted_at, o.validated_at
                        FROM t_service_order o
                        JOIN m_service s ON s.id = o.service_id
                        WHERE o.encounter_id = ? AND o.status = 'VALIDATED' AND btrim(s.loinc_code) <> '' AND o.specimen_code IS NOT NULL
                        ORDER BY o.created_at""",
                (row, index) -> new LabRow(row.getObject("id", UUID.class), row.getString("loinc_code"), row.getString("name"),
                        row.getString("specimen"), row.getString("specimen_code"), row.getString("result"),
                        row.getObject("created_at", OffsetDateTime.class).toInstant(),
                        row.getObject("performed_at", OffsetDateTime.class).toInstant(),
                        row.getObject("resulted_at", OffsetDateTime.class).toInstant(),
                        row.getObject("validated_at", OffsetDateTime.class).toInstant()),
                encounterId);
        for (LabRow lab : results) {
            String requestId = sendOnce(credentials, lab.id(), "ServiceRequest", () -> labRequestResource(lab, subject));
            String specimenId = sendOnce(credentials, lab.id(), "Specimen", () -> specimenResource(lab, subject, requestId));
            String observationId = sendOnce(credentials, lab.id(), "Observation",
                    () -> labObservationResource(lab, subject, requestId, specimenId));
            sendOnce(credentials, lab.id(), "DiagnosticReport",
                    () -> diagnosticReportResource(lab, subject, requestId, specimenId, observationId));
        }
    }

    private void sendRadiology(Credentials credentials, Subject subject, UUID encounterId) {
        List<RadiologyRow> orders = jdbc.query("""
                        SELECT o.id, o.accession_number, s.loinc_code, s.name, o.created_at
                        FROM t_service_order o
                        JOIN m_service s ON s.id = o.service_id
                        WHERE o.encounter_id = ? AND o.status <> 'CANCELLED' AND o.accession_number IS NOT NULL
                          AND btrim(s.loinc_code) <> ''
                        ORDER BY o.created_at""",
                (row, index) -> new RadiologyRow(row.getObject("id", UUID.class), row.getString("accession_number"),
                        row.getString("loinc_code"), row.getString("name"),
                        row.getObject("created_at", OffsetDateTime.class).toInstant()),
                encounterId);
        for (RadiologyRow order : orders) {
            sendOnce(credentials, order.id(), "ServiceRequest", () -> radiologyRequestResource(order, subject));
        }
    }

    private static Map<String, Object> radiologyRequestResource(RadiologyRow order, Subject subject) {
        Map<String, Object> resource = new LinkedHashMap<>();
        resource.put("resourceType", "ServiceRequest");
        resource.put("identifier", List.of(
                Map.of("system", "http://sys-ids.kemkes.go.id/servicerequest/" + subject.organizationId(), "value", order.id().toString()),
                Map.of("type", coding("http://terminology.hl7.org/CodeSystem/v2-0203", "ACSN", "Accession ID"),
                        "system", "http://sys-ids.kemkes.go.id/acsn/" + subject.organizationId(), "value", order.accessionNumber())));
        resource.put("status", "active");
        resource.put("intent", "order");
        resource.put("category", List.of(coding("http://snomed.info/sct", "363679005", "Imaging")));
        resource.put("code", coding("http://loinc.org", order.loinc(), order.name()));
        resource.put("subject", subject.patient());
        resource.put("encounter", subject.encounter());
        resource.put("authoredOn", FHIR_TIME.format(order.orderedAt()));
        resource.put("requester", Map.of("reference", "Practitioner/" + subject.practitionerId()));
        resource.put("performer", subject.organization());
        return resource;
    }

    private static Map<String, Object> labIdentifier(String type, LabRow lab, Subject subject) {
        return Map.of("system", "http://sys-ids.kemkes.go.id/" + type + "/" + subject.organizationId(), "value", lab.id().toString());
    }

    private static Map<String, Object> labRequestResource(LabRow lab, Subject subject) {
        Map<String, Object> resource = new LinkedHashMap<>();
        resource.put("resourceType", "ServiceRequest");
        resource.put("identifier", List.of(labIdentifier("servicerequest", lab, subject)));
        resource.put("status", "completed");
        resource.put("intent", "order");
        resource.put("category", List.of(coding("http://snomed.info/sct", "108252007", "Laboratory procedure")));
        resource.put("code", coding("http://loinc.org", lab.loinc(), lab.name()));
        resource.put("subject", subject.patient());
        resource.put("encounter", subject.encounter());
        resource.put("authoredOn", FHIR_TIME.format(lab.orderedAt()));
        resource.put("requester", Map.of("reference", "Practitioner/" + subject.practitionerId()));
        resource.put("performer", subject.organization());
        return resource;
    }

    private static Map<String, Object> specimenResource(LabRow lab, Subject subject, String requestId) {
        Map<String, Object> resource = new LinkedHashMap<>();
        resource.put("resourceType", "Specimen");
        resource.put("identifier", List.of(labIdentifier("specimen", lab, subject)));
        resource.put("status", "available");
        resource.put("type", coding("http://snomed.info/sct", lab.specimenCode(), lab.specimen()));
        resource.put("subject", subject.patient());
        resource.put("request", List.of(Map.of("reference", "ServiceRequest/" + requestId)));
        resource.put("collection", Map.of("collectedDateTime", FHIR_TIME.format(lab.collectedAt())));
        return resource;
    }

    private static Map<String, Object> labObservationResource(LabRow lab, Subject subject, String requestId, String specimenId) {
        Map<String, Object> resource = new LinkedHashMap<>();
        resource.put("resourceType", "Observation");
        resource.put("identifier", List.of(labIdentifier("observation", lab, subject)));
        resource.put("basedOn", List.of(Map.of("reference", "ServiceRequest/" + requestId)));
        resource.put("status", "final");
        resource.put("category", List.of(coding("http://terminology.hl7.org/CodeSystem/observation-category", "laboratory", "Laboratory")));
        resource.put("code", coding("http://loinc.org", lab.loinc(), lab.name()));
        resource.put("subject", subject.patient());
        resource.put("encounter", subject.encounter());
        resource.put("specimen", Map.of("reference", "Specimen/" + specimenId));
        resource.put("effectiveDateTime", FHIR_TIME.format(lab.resultedAt()));
        resource.put("issued", FHIR_TIME.format(lab.validatedAt()));
        resource.put("performer", subject.organization());
        resource.put("valueString", lab.result());
        return resource;
    }

    private static Map<String, Object> diagnosticReportResource(LabRow lab, Subject subject, String requestId, String specimenId,
                                                                String observationId) {
        Map<String, Object> resource = new LinkedHashMap<>();
        resource.put("resourceType", "DiagnosticReport");
        resource.put("identifier", List.of(Map.of(
                "system", "http://sys-ids.kemkes.go.id/diagnostic/" + subject.organizationId() + "/lab",
                "value", lab.id().toString())));
        resource.put("basedOn", List.of(Map.of("reference", "ServiceRequest/" + requestId)));
        resource.put("status", "final");
        resource.put("category", List.of(coding("http://terminology.hl7.org/CodeSystem/v2-0074", "LAB", "Laboratory")));
        resource.put("code", coding("http://loinc.org", lab.loinc(), lab.name()));
        resource.put("subject", subject.patient());
        resource.put("encounter", subject.encounter());
        resource.put("effectiveDateTime", FHIR_TIME.format(lab.resultedAt()));
        resource.put("issued", FHIR_TIME.format(lab.validatedAt()));
        resource.put("performer", subject.organization());
        resource.put("specimen", List.of(Map.of("reference", "Specimen/" + specimenId)));
        resource.put("result", List.of(Map.of("reference", "Observation/" + observationId)));
        return resource;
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
                        "numerator", quantity(DRUG_FORMS.get(ingredient.unit().toLowerCase(Locale.ROOT)), ingredient.unit(), ingredient.quantity()),
                        "denominator", Map.of("value", medication.prescribedQuantity(), "system", DRUG_FORM_SYSTEM, "code", medication.form())));
    }

    private static Map<String, Object> quantity(MedicationRow medication, int value) {
        return quantity(medication.compound() ? medication.form() : DRUG_FORMS.get(medication.unit().toLowerCase(Locale.ROOT)),
                medication.unit(), value);
    }

    private static Map<String, Object> quantity(String form, String unit, int value) {
        return form == null
                ? Map.of("value", value, "unit", unit, "system", "http://unitsofmeasure.org",
                "code", "{" + unit.replaceAll("\\s+", "_") + "}")
                : Map.of("value", value, "unit", form, "system", DRUG_FORM_SYSTEM, "code", form);
    }

    private static Map<String, Object> coding(String system, String code, String display) {
        return Map.of("coding", List.of(Map.of("system", system, "code", code, "display", display)));
    }

    private static Map<String, Object> period(Instant start, Instant end) {
        return Map.of("start", FHIR_TIME.format(start), "end", FHIR_TIME.format(end));
    }
}
