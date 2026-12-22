package org.iqmalr.hms;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConsentLinkAcceptanceTest extends ConcurrencyTestSupport {
    @BeforeEach
    void resetStub() {
        SATUSEHAT.reset();
    }

    Clinic clinicWithCredentials() throws Exception {
        Clinic clinic = newClinic(10);
        giveCredentials(clinic, "rme-" + SEQUENCE.incrementAndGet());
        return clinic;
    }

    String path(String encounterId) {
        return "/api/v1/encounters/" + encounterId + "/consent-link";
    }

    long auditEntries(String encounterId) {
        return jdbc.queryForObject("SELECT count(*) FROM t_audit_log WHERE entity_type = 'ConsentLink' AND entity_id = ?",
                Long.class, encounterId);
    }

    @Test
    void theEncountersDoctorGetsALinkAndItIsAudited() throws Exception {
        Clinic clinic = clinicWithCredentials();
        String patientId = patientWithNik(clinic);
        String encounterId = encounterInConsultation(clinic, patientId);

        assertEquals("https://example.test/consent",
                post(201, path(encounterId), clinic.doctor(), null).path("verificationUrl").asString());
        assertEquals("P02478375538",
                jdbc.queryForObject("SELECT ihs_number FROM m_patient WHERE id = ?::uuid", String.class, patientId));
        assertEquals(1, auditEntries(encounterId));
    }

    @Test
    void otherDoctorsRolesAndFacilitiesAreRefused() throws Exception {
        Clinic clinic = clinicWithCredentials();
        String encounterId = encounterInConsultation(clinic, patientWithNik(clinic));
        String username = "otherdoctor" + SEQUENCE.incrementAndGet();
        createUser(clinic.admin(), username, "DOCTOR", clinic.facilityId());

        post(403, path(encounterId), login(username), null);
        post(403, path(encounterId), clinic.nurse(), null);
        post(404, path(encounterId), clinicWithCredentials().doctor(), null);
        assertEquals(0, SATUSEHAT.calls().size());
    }

    @Test
    void aLinkIsRefusedOutsideTheConsultation() throws Exception {
        Clinic clinic = clinicWithCredentials();

        post(409, path(newEncounter(clinic, patientWithNik(clinic))), clinic.doctor(), null);
        assertEquals(0, SATUSEHAT.calls().size());
    }

    @Test
    void missingSatusehatDataIsAConflict() throws Exception {
        Clinic clinic = clinicWithCredentials();
        String withoutNik = encounterInConsultation(clinic);
        post(409, path(withoutNik), clinic.doctor(), null);

        jdbc.update("UPDATE m_practitioner SET satusehat_practitioner_id = NULL WHERE name LIKE 'dr. Test %' AND id = "
                + "(SELECT practitioner_id FROM t_encounter WHERE id = ?::uuid)", withoutNik);
        post(409, path(withoutNik), clinic.doctor(), null);
        assertEquals(0, SATUSEHAT.calls().size());
    }

    @Test
    void aSatusehatFailureIsABadGatewayAndIsNotAudited() throws Exception {
        Clinic clinic = clinicWithCredentials();
        String encounterId = encounterInConsultation(clinic, patientWithNik(clinic));
        post(201, path(encounterId), clinic.doctor(), null);

        for (int status : new int[]{400, 500}) {
            SATUSEHAT.failResourceCallsWith(status);
            post(502, path(encounterId), clinic.doctor(), null);
        }
        assertEquals(1, auditEntries(encounterId));
    }
}
