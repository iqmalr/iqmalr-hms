package org.iqmalr.hms;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClaimDataTest extends ConcurrencyTestSupport {
    @Test
    void claimDataNeedsEndedCareAndCarriesCodesAndCharges() throws Exception {
        ensureIcd10();
        Clinic clinic = newClinic(5);
        String encounter = encounterInConsultation(clinic);
        String path = "/api/v1/encounters/" + encounter + "/claim-data";
        get(409, path, clinic.cashier());

        String service = post(201, "/api/v1/services", clinic.admin(), Map.of(
                "name", "Nebulizer", "category", "PROCEDURE", "price", 50000, "icd9Code", "93.94")).path("id").asString();
        put(200, "/api/v1/encounters/" + encounter + "/note", clinic.doctor(), Map.of(
                "assessment", "URI",
                "diagnoses", List.of(Map.of("icd10Code", "J06.9", "primary", true)),
                "procedures", List.of(Map.of("serviceId", service, "quantity", 1))));
        post(200, "/api/v1/encounters/" + encounter + "/note/sign", clinic.doctor(), null);

        get(403, path, clinic.registration());
        JsonNode claim = get(200, path, clinic.cashier());
        assertEquals("J06.9", claim.path("diagnoses").get(0).path("code").asString());
        assertTrue(claim.path("diagnoses").get(0).path("primary").asBoolean());
        assertEquals("93.94", claim.path("procedures").get(0).path("icd9Code").asString());
        assertEquals(1, claim.path("lengthOfStay").asInt());
        assertEquals(60000, claim.path("totalCharges").asLong());
    }
}
