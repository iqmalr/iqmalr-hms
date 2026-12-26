package org.iqmalr.hms;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SurgeryTest extends ConcurrencyTestSupport {
    @Test
    void surgeryIsBookedWithoutOverlapPerformedReportedAndCharged() throws Exception {
        Clinic clinic = newClinic(5);
        String theatre = post(201, "/api/v1/theatres", clinic.admin(), Map.of("name", "OT 1")).path("id").asString();
        String service = post(201, "/api/v1/services", clinic.admin(), Map.of(
                "name", "Appendectomy", "category", "SURGERY", "price", 2000000)).path("id").asString();
        String surgeon = jdbc.queryForObject("SELECT practitioner_id::text FROM m_practice_schedule WHERE id = ?::uuid",
                String.class, clinic.scheduleId());
        String encounter = encounterInConsultation(clinic);
        String other = encounterInConsultation(clinic);
        String order = order(clinic, encounter, service);
        String second = order(clinic, other, service);
        Map<String, Object> nine = booking(theatre, surgeon, "09:00", "11:00");

        post(409, "/api/v1/orders/" + order + "/perform", clinic.nurse(), null);
        put(200, "/api/v1/orders/" + order + "/theatre-booking", clinic.nurse(), nine);
        put(409, "/api/v1/orders/" + second + "/theatre-booking", clinic.nurse(), booking(theatre, surgeon, "10:00", "12:00"));
        put(400, "/api/v1/orders/" + second + "/theatre-booking", clinic.nurse(), booking(theatre, surgeon, "12:00", "12:00"));
        put(200, "/api/v1/orders/" + second + "/theatre-booking", clinic.nurse(), booking(theatre, surgeon, "11:00", "12:00"));
        assertEquals(2, get(200, "/api/v1/theatre-schedule?date=2030-01-01", clinic.nurse()).size());

        post(200, "/api/v1/orders/" + second + "/cancel", clinic.doctor(), Map.of("reason", "Postponed"));
        assertEquals(1, get(200, "/api/v1/theatre-schedule?date=2030-01-01", clinic.nurse()).size());

        post(200, "/api/v1/orders/" + order + "/perform", clinic.nurse(), null);
        call(403, HttpMethod.POST, "/api/v1/orders/" + order + "/result", clinic.nurse(), Map.of("result", "Done"));
        post(200, "/api/v1/orders/" + order + "/result", clinic.doctor(), Map.of("result", "Appendix removed"));
        ensureIcd10();
        put(200, "/api/v1/encounters/" + encounter + "/note", clinic.doctor(), noteBody());
        post(200, "/api/v1/encounters/" + encounter + "/note/sign", clinic.doctor(), null);
        assertEquals(2010000, invoiceOf(clinic, encounter).path("invoice").path("totalAmount").asLong());
    }

    private String order(Clinic clinic, String encounter, String service) throws Exception {
        return post(201, "/api/v1/encounters/" + encounter + "/orders", clinic.doctor(), Map.of("serviceId", service))
                .path("id").asString();
    }

    private static Map<String, Object> booking(String theatre, String surgeon, String from, String until) {
        String day = LocalDate.of(2030, 1, 1) + "T";
        return Map.of("theatreId", theatre, "surgeonId", surgeon,
                "startsAt", day + from + ":00+07:00", "endsAt", day + until + ":00+07:00");
    }
}
