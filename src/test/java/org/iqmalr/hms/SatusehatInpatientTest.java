package org.iqmalr.hms;

import org.iqmalr.hms.scheduler.OutboxWorker;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SatusehatInpatientTest extends ConcurrencyTestSupport {
    @Autowired OutboxWorker worker;

    @Test
    void aStayIsSentWithItsBedDosesAndValidatedResult() throws Exception {
        jdbc.update("UPDATE t_outbox_event SET status = 'DEAD' WHERE status IN ('PENDING', 'FAILED')");
        SATUSEHAT.reset();
        ensureIcd10();
        Clinic clinic = newClinic(5);
        giveCredentials(clinic, "client-inpatient");
        String medicine = stockedMedicine(clinic, 1000, 5);
        jdbc.update("UPDATE m_medicine SET kfa_code = '93000001' WHERE id = ?::uuid", medicine);
        String lab = post(201, "/api/v1/services", clinic.admin(), Map.of(
                "name", "Haemoglobin", "category", "LABORATORY", "price", 20000, "loincCode", "718-7")).path("id").asString();

        String ward = post(201, "/api/v1/wards", clinic.admin(), Map.of("name", "Ward " + SEQUENCE.incrementAndGet()))
                .path("id").asString();
        String room = post(201, "/api/v1/rooms", clinic.admin(),
                Map.of("wardId", ward, "name", "Room 1", "careClass", "CLASS_2")).path("id").asString();
        String bed = post(201, "/api/v1/beds", clinic.admin(), Map.of("roomId", room, "code", "A")).path("id").asString();
        String practitioner = jdbc.queryForObject("SELECT practitioner_id::text FROM m_practice_schedule WHERE id = ?::uuid",
                String.class, clinic.scheduleId());
        String stay = post(201, "/api/v1/admissions", clinic.registration(), Map.of(
                "patientId", patientWithNik(clinic), "bedId", bed, "departmentId", clinic.departmentId(),
                "practitionerId", practitioner)).path("encounterId").asString();
        String base = "/api/v1/encounters/" + stay;

        String medication = post(201, base + "/medication-orders", clinic.doctor(),
                Map.of("medicineId", medicine, "quantity", 2)).path("id").asString();
        post(201, "/api/v1/medication-orders/" + medication + "/administrations", clinic.nurse(), null);
        String order = post(201, base + "/orders", clinic.doctor(), Map.of("serviceId", lab)).path("id").asString();
        post(200, "/api/v1/orders/" + order + "/perform", clinic.nurse(),
                Map.of("specimen", "Venous blood", "specimenCode", "122555007"));
        post(200, "/api/v1/orders/" + order + "/result", clinic.nurse(), Map.of("result", "Hb 14"));

        String xray = post(201, "/api/v1/services", clinic.admin(), Map.of(
                "name", "Chest X-ray", "category", "RADIOLOGY", "price", 80000, "loincCode", "24648-8")).path("id").asString();
        String imagingOrder = post(201, base + "/orders", clinic.doctor(), Map.of("serviceId", xray)).path("id").asString();
        post(200, "/api/v1/orders/" + imagingOrder + "/perform", clinic.nurse(), Map.of());

        put(200, base + "/note", clinic.doctor(), noteBody());
        post(200, base + "/note/sign", clinic.doctor(), null);
        post(200, "/api/v1/admissions/" + stay + "/discharge", clinic.doctor(), null);
        JsonNode invoice = invoiceOf(clinic, stay).path("invoice");
        post(201, "/api/v1/invoices/" + invoice.path("id").asString() + "/payments", clinic.cashier(),
                Map.of("amount", invoice.path("totalAmount").asLong(), "method", "CASH"));

        worker.poll();
        assertEquals("DEAD", statusOf(stay));
        jdbc.update("UPDATE m_bed SET satusehat_location_id = 'bed-location' WHERE id = ?::uuid", bed);
        jdbc.update("UPDATE t_outbox_event SET status = 'PENDING', next_attempt_at = now() WHERE aggregate_id = ?::uuid", stay);
        worker.poll();

        assertEquals("SENT", statusOf(stay));
        assertEquals(1, SATUSEHAT.count("POST", "/MedicationRequest"));
        assertEquals(1, SATUSEHAT.count("POST", "/MedicationAdministration"));
        assertEquals(0, SATUSEHAT.count("POST", "/DiagnosticReport"));
        String encounter = SATUSEHAT.calls().stream().filter(call -> call.method().equals("PUT")).findFirst().orElseThrow().body();
        assertTrue(encounter.contains("\"IMP\"") && encounter.contains("Location/bed-location") && encounter.contains("Kelas 2"), encounter);

        String imaging = SATUSEHAT.calls().stream().filter(call -> call.body().contains("\"ServiceRequest\""))
                .findFirst().orElseThrow().body();
        assertTrue(imaging.contains("\"ACSN\"") && imaging.matches(".*/acsn/[^/\"]+\",\"value\":\"R\\d{11}\".*|.*\"value\":\"R\\d{11}\".*/acsn/.*"), imaging);

        post(200, "/api/v1/orders/" + order + "/validate", clinic.doctor(), null);
        assertEquals("PENDING", statusOf(stay));
        jdbc.update("UPDATE t_outbox_event SET next_attempt_at = now() - interval '1 second' WHERE aggregate_id = ?::uuid", stay);
        worker.poll();

        assertEquals("SENT", statusOf(stay));
        assertEquals(2, SATUSEHAT.count("POST", "/ServiceRequest"));
        for (String type : new String[]{"Specimen", "DiagnosticReport", "MedicationRequest", "Encounter"}) {
            assertEquals(1, SATUSEHAT.count("POST", "/" + type), type);
        }
        String report = SATUSEHAT.calls().stream().filter(call -> call.body().contains("\"DiagnosticReport\""))
                .findFirst().orElseThrow().body();
        assertTrue(report.matches(".*sys-ids\\.kemkes\\.go\\.id/diagnostic/[^/\"]+/lab\".*"), report);
    }

    private String statusOf(String encounterId) {
        return jdbc.queryForObject("SELECT status FROM t_outbox_event WHERE aggregate_id = ?::uuid", String.class, encounterId);
    }
}
