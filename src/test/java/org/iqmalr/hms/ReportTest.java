package org.iqmalr.hms;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReportTest extends ConcurrencyTestSupport {
    private static final String VISITS = "/api/v1/reports/visits";

    @Test
    void visitsAreCountedPerDepartmentAndStatusWithinTheFacility() throws Exception {
        Clinic clinic = newClinic(5);
        Clinic other = newClinic(5);
        newEncounter(clinic);
        newEncounter(clinic);
        encounterInConsultation(clinic);

        Map<String, Long> totals = new HashMap<>();
        for (JsonNode row : get(200, VISITS, clinic.admin())) {
            assertEquals(clinic.departmentId(), row.path("departmentId").asString());
            assertEquals("AMB", row.path("type").asString());
            totals.put(row.path("status").asString(), row.path("total").asLong());
        }

        assertEquals(Map.of("REGISTERED", 2L, "IN_CONSULTATION", 1L), totals);
        assertEquals(0, get(200, VISITS, other.admin()).size());
        assertEquals(0, get(200, VISITS + "?to=" + LocalDate.now(ZONE).minusDays(1) + "&from="
                + LocalDate.now(ZONE).minusDays(7), clinic.admin()).size());
        get(403, VISITS, clinic.cashier());
    }
}
