package org.iqmalr.hms;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StaffShiftTest extends ConcurrencyTestSupport {
    private static final String SHIFTS = "/api/v1/staff-shifts";

    @Test
    void adminBuildsTheRosterOfTheFacility() throws Exception {
        Clinic clinic = newClinic(5);
        Clinic other = newClinic(5);
        String today = LocalDate.now(ZONE).toString();
        String tomorrow = LocalDate.now(ZONE).plusDays(1).toString();
        String username = "staff" + SEQUENCE.incrementAndGet();
        String staff = createUser(clinic.admin(), username, "NURSE", clinic.facilityId());
        Map<String, Object> night = Map.of("userId", staff, "date", today, "shift", "NIGHT");

        String shift = post(201, SHIFTS, clinic.admin(), night).path("id").asString();
        post(201, SHIFTS, clinic.admin(), Map.of("userId", staff, "date", today, "shift", "MORNING"));
        post(201, SHIFTS, clinic.admin(), Map.of("userId", staff, "date", tomorrow, "shift", "MORNING"));
        post(409, SHIFTS, clinic.admin(), night);
        post(404, SHIFTS, other.admin(), night);
        post(403, SHIFTS, clinic.nurse(), night);

        JsonNode roster = get(200, SHIFTS, clinic.cashier());
        assertEquals(2, roster.size());
        assertEquals("MORNING", roster.get(0).path("shift").asString());
        assertEquals("NIGHT", roster.get(1).path("shift").asString());
        assertEquals(username, roster.get(1).path("username").asString());
        assertEquals(3, get(200, SHIFTS + "?from=" + today + "&to=" + tomorrow, clinic.admin()).size());
        assertEquals(0, get(200, SHIFTS, other.admin()).size());

        call(404, HttpMethod.DELETE, SHIFTS + "/" + shift, other.admin(), null);
        call(403, HttpMethod.DELETE, SHIFTS + "/" + shift, clinic.nurse(), null);
        call(200, HttpMethod.DELETE, SHIFTS + "/" + shift, clinic.admin(), null);
        assertEquals(1, get(200, SHIFTS, clinic.admin()).size());
    }
}
