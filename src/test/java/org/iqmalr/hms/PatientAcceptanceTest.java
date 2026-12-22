package org.iqmalr.hms;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PatientAcceptanceTest extends ConcurrencyTestSupport {
    static final String PATH = "/api/v1/patients";

    String uniqueNik() {
        return "%016d".formatted(3_200_000_000_000_000L + SEQUENCE.incrementAndGet());
    }

    Map<String, Object> person(String name, String birthDate, String nik) {
        Map<String, Object> body = new HashMap<>(Map.of("fullName", name, "birthDate", birthDate, "sex", "FEMALE", "payerType", "SELF_PAY"));
        if (nik != null) {
            body.put("nik", nik);
        }
        return body;
    }

    long mrnCounter() {
        return jdbc.queryForObject("SELECT last_value FROM m_mrn_counter WHERE id = 1", Long.class);
    }

    @Test
    void aRejectedRegistrationDoesNotConsumeAnMrn() throws Exception {
        Clinic clinic = newClinic(1);
        String nik = uniqueNik();
        post(201, PATH, clinic.registration(), person("Rani Pertama " + SEQUENCE.incrementAndGet(), "1991-02-03", nik));
        long before = mrnCounter();

        post(400, PATH, clinic.registration(), person("Bad Nik", "1991-02-03", "123"));
        post(400, PATH, clinic.registration(), person("", "1991-02-03", null));
        post(400, PATH, clinic.registration(), person("Future Birth", "2999-01-01", null));
        Map<String, Object> bpjsWithoutNumber = person("Bpjs Tanpa Nomor", "1991-02-03", null);
        bpjsWithoutNumber.put("payerType", "BPJS");
        post(400, PATH, clinic.registration(), bpjsWithoutNumber);
        post(409, PATH, clinic.registration(), person("Nama Lain " + SEQUENCE.incrementAndGet(), "1980-01-01", nik));

        assertEquals(before, mrnCounter());
        long mrn = Long.parseLong(post(201, PATH, clinic.registration(), person("Rani Kedua " + SEQUENCE.incrementAndGet(), "1991-02-03", null))
                .path("mrn").asString());
        assertEquals(before + 1, mrn);
    }

    @Test
    void anExistingNikIsRefusedOnCreateAndOnUpdate() throws Exception {
        Clinic clinic = newClinic(1);
        String nik = uniqueNik();
        post(201, PATH, clinic.registration(), person("Pemilik Nik " + SEQUENCE.incrementAndGet(), "1985-05-05", nik));
        String other = post(201, PATH, clinic.registration(), person("Orang Lain " + SEQUENCE.incrementAndGet(), "1986-06-06", null))
                .path("id").asString();

        post(409, PATH, clinic.registration(), person("Peniru Nik " + SEQUENCE.incrementAndGet(), "1987-07-07", nik));
        put(409, PATH + "/" + other, clinic.registration(), person("Orang Lain " + SEQUENCE.incrementAndGet(), "1986-06-06", nik));
    }

    @Test
    void aSameNameAndBirthDateReturnsCandidatesUnlessTheNewPersonIsConfirmed() throws Exception {
        Clinic clinic = newClinic(1);
        String name = "Siti Aminah " + SEQUENCE.incrementAndGet();
        String first = post(201, PATH, clinic.registration(), person(name, "1992-04-04", null)).path("id").asString();

        JsonNode candidates = post(409, PATH, clinic.registration(), person(name.toUpperCase(), "1992-04-04", null));
        assertEquals(1, candidates.size());
        assertEquals(first, candidates.path(0).path("id").asString());

        Map<String, Object> confirmed = person(name.toUpperCase(), "1992-04-04", null);
        confirmed.put("confirmNewPerson", true);
        post(201, PATH, clinic.registration(), confirmed);
        post(201, PATH, clinic.registration(), person(name, "1992-04-05", null));
    }

    @Test
    void theNikIsNotStoredAsPlainTextAndSearchFindsItByHash() throws Exception {
        Clinic clinic = newClinic(1);
        String nik = uniqueNik();
        String id = post(201, PATH, clinic.registration(), person("Nik Tersandi " + SEQUENCE.incrementAndGet(), "1990-01-01", nik))
                .path("id").asString();

        assertFalse(jdbc.queryForObject("SELECT nik_encrypted FROM m_patient WHERE id = ?::uuid", String.class, id).contains(nik));
        assertFalse(jdbc.queryForObject("SELECT nik_hash FROM m_patient WHERE id = ?::uuid", String.class, id).contains(nik));
        JsonNode found = get(200, PATH + "?nik=" + nik, clinic.registration()).path("content");
        assertEquals(1, found.size());
        assertEquals(id, found.path(0).path("id").asString());
    }

    @Test
    void searchByMrnAndByNameWithBirthDateIsPaged() throws Exception {
        Clinic clinic = newClinic(1);
        String name = "Dewi Lestari " + SEQUENCE.incrementAndGet();
        JsonNode first = post(201, PATH, clinic.registration(), person(name, "1993-03-03", null));
        Map<String, Object> second = person(name, "1993-03-03", null);
        second.put("confirmNewPerson", true);
        post(201, PATH, clinic.registration(), second);

        assertEquals(first.path("id").asString(),
                get(200, PATH + "?mrn=" + first.path("mrn").asString(), clinic.nurse()).path("content").path(0).path("id").asString());
        String byName = PATH + "?name=" + name.replace(" ", "%20") + "&birthDate=1993-03-03&size=1&sort=mrn&page=";
        JsonNode firstPage = get(200, byName + 0, clinic.nurse()).path("content");
        JsonNode secondPage = get(200, byName + 1, clinic.nurse()).path("content");
        assertEquals(1, firstPage.size());
        assertEquals(1, secondPage.size());
        assertEquals(first.path("id").asString(), firstPage.path(0).path("id").asString());
        assertFalse(firstPage.path(0).path("id").asString().equals(secondPage.path(0).path("id").asString()));
        assertEquals(0, get(200, byName + 2, clinic.nurse()).path("content").size());
        assertEquals(0, get(200, PATH + "?name=" + name.replace(" ", "%20") + "&birthDate=1999-09-09", clinic.nurse()).path("content").size());
    }

    @Test
    void onlyRegistrationAndAdminSeeTheFullNik() throws Exception {
        Clinic clinic = newClinic(1);
        String nik = uniqueNik();
        String id = post(201, PATH, clinic.registration(), person("Nik Tertutup " + SEQUENCE.incrementAndGet(), "1990-01-01", nik))
                .path("id").asString();

        assertEquals(nik, get(200, PATH + "/" + id, clinic.registration()).path("nik").asString());
        assertEquals(nik, get(200, PATH + "/" + id, clinic.admin()).path("nik").asString());
        String masked = "*".repeat(12) + nik.substring(12);
        for (String token : new String[]{clinic.doctor(), clinic.nurse(), clinic.pharmacist()}) {
            assertEquals(masked, get(200, PATH + "/" + id, token).path("nik").asString());
        }
        get(403, PATH + "/" + id, clinic.cashier());
    }

    @Test
    void openingAPatientDetailWritesOneAuditEntry() throws Exception {
        Clinic clinic = newClinic(1);
        String id = newPatient(clinic);
        long before = readAudits(id);

        get(200, PATH + "/" + id, clinic.doctor());

        assertEquals(before + 1, readAudits(id));
        assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM t_audit_log
                WHERE action = 'READ' AND entity_type = 'Patient' AND patient_id = ?::uuid
                  AND facility_id = ?::uuid AND username LIKE 'doctor%'""", Integer.class, id, clinic.facilityId()));
    }

    @Test
    void aPatientRegisteredInOneFacilityIsFoundInAnotherByMrn() throws Exception {
        Clinic clinicA = newClinic(1);
        Clinic clinicB = newClinic(1);
        JsonNode patient = post(201, PATH, clinicA.registration(), person("Pasien Lintas " + SEQUENCE.incrementAndGet(), "1990-01-01", null));

        JsonNode found = get(200, PATH + "?mrn=" + patient.path("mrn").asString(), clinicB.doctor()).path("content");

        assertEquals(1, found.size());
        assertEquals(patient.path("id").asString(), found.path(0).path("id").asString());
    }

    @Test
    void aPatientWithoutEncountersIsSoftDeletedAndOneWithEncountersIsKept() throws Exception {
        Clinic clinic = newClinic(5);
        String unused = newPatient(clinic);
        String visited = newPatient(clinic);
        post(201, "/api/v1/encounters", clinic.registration(), visitBody(clinic, visited));

        call(409, HttpMethod.DELETE, PATH + "/" + visited, clinic.registration(), null);
        call(200, HttpMethod.DELETE, PATH + "/" + unused, clinic.registration(), null);

        get(404, PATH + "/" + unused, clinic.registration());
        assertTrue(jdbc.queryForObject("SELECT deleted_at IS NOT NULL FROM m_patient WHERE id = ?::uuid", Boolean.class, unused));
        get(200, PATH + "/" + visited, clinic.registration());
    }

    @Test
    void anAllergyNeedsAMedicineOrText() throws Exception {
        Clinic clinic = newClinic(1);
        String id = newPatient(clinic);

        post(400, PATH + "/" + id + "/allergies", clinic.nurse(), Map.of("note", "rash"));
        post(403, PATH + "/" + id + "/allergies", clinic.registration(), Map.of("substanceText", "penicillin"));
        String allergyId = post(201, PATH + "/" + id + "/allergies", clinic.nurse(), Map.of("substanceText", "penicillin"))
                .path("id").asString();
        assertEquals(1, get(200, PATH + "/" + id, clinic.doctor()).path("allergies").size());

        call(200, HttpMethod.DELETE, PATH + "/" + id + "/allergies/" + allergyId, clinic.nurse(), null);
        assertEquals(0, get(200, PATH + "/" + id, clinic.doctor()).path("allergies").size());
    }

    private long readAudits(String patientId) {
        return jdbc.queryForObject("SELECT count(*) FROM t_audit_log WHERE action = 'READ' AND patient_id = ?::uuid", Long.class, patientId);
    }
}
