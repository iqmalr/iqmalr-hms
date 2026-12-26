package org.iqmalr.hms;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ReferralTest extends ConcurrencyTestSupport {
    @Test
    void registrationRecordsIncomingReferralsAndOnlyADoctorRefersOut() throws Exception {
        ensureIcd10();
        Clinic clinic = newClinic(5);
        String encounter = post(201, "/api/v1/encounters", clinic.registration(), Map.of(
                "patientId", newPatient(clinic), "scheduleId", clinic.scheduleId(), "visitDate", LocalDate.now(ZONE).toString()))
                .path("id").asString();
        String path = "/api/v1/encounters/" + encounter + "/referrals";

        post(201, path, clinic.registration(), referral("IN", "J06.9"));
        post(403, path, clinic.registration(), referral("OUT", "J06.9"));
        post(400, path, clinic.doctor(), referral("OUT", "XXX"));
        post(201, path, clinic.doctor(), referral("OUT", "J06.9"));

        assertEquals(2, get(200, path, clinic.nurse()).size());
        assertThrows(Exception.class, () -> jdbc.update("UPDATE t_referral SET reason = 'x' WHERE encounter_id = ?::uuid", encounter));

        post(200, "/api/v1/encounters/" + encounter + "/cancel", clinic.registration(), Map.of("reason", "Left"));
        post(409, path, clinic.registration(), referral("IN", "J06.9"));
    }

    private static Map<String, Object> referral(String direction, String code) {
        return Map.of("direction", direction, "facilityName", "RS Harapan", "diagnosisCode", code, "reason", "Further care");
    }
}
