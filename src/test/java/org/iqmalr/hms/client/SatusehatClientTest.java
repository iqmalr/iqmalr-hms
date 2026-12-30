package org.iqmalr.hms.client;

import org.iqmalr.hms.exception.SatusehatException;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SatusehatClientTest {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String IHS = "https://fhir.kemkes.go.id/id/ihs-number";
    private static final String NIK = "https://fhir.kemkes.go.id/id/nik";

    @Test
    void skipsDuplicateEntryWithoutIhsNumber() {
        String bundle = """
                {"entry": [
                  {"resource": {"id": "6f1c2d9e-0000-4000-8000-000000000000", "identifier": [{"system": "%s", "value": "9271060312000001"}]}},
                  {"resource": {"id": "P02478375538", "identifier": [{"system": "%s", "value": "P02478375538"}]}}
                ]}""".formatted(NIK, IHS);

        assertEquals("P02478375538", SatusehatClient.ihsNumberFrom(JSON.readTree(bundle)));
    }

    @Test
    void neverFallsBackToResourceId() {
        String bundle = """
                {"entry": [{"resource": {"id": "6f1c2d9e-0000-4000-8000-000000000000"}}]}""";

        assertNull(SatusehatClient.ihsNumberFrom(JSON.readTree(bundle)));
    }

    @Test
    void emptyBundleHasNoIhsNumber() {
        assertNull(SatusehatClient.ihsNumberFrom(JSON.readTree("{\"entry\": []}")));
    }

    @Test
    void readsTheConsentLink() {
        String response = """
                {"data": {"verificationUrl": "https://example.test/consent", "status": "PENDING",
                          "expiredAt": "2026-12-19T02:07:24.431244876Z"}}""";

        SatusehatClient.ConsentLink link = SatusehatClient.consentLinkFrom(JSON.readTree(response));

        assertEquals("https://example.test/consent", link.verificationUrl());
        assertEquals("PENDING", link.status());
        assertEquals(OffsetDateTime.parse("2026-12-19T02:07:24.431244876Z"), link.expiredAt());
    }

    @Test
    void readsTheNationalEmrLink() {
        String response = """
                {"data": {"shlinkUrl": "https://example.test/emr", "partial": true, "warnings": ["incomplete"],
                          "expiredAt": "2026-08-12T11:31:10Z"}}""";

        SatusehatClient.NationalEmrLink link = SatusehatClient.nationalEmrLinkFrom(JSON.readTree(response));

        assertEquals("https://example.test/emr", link.shlinkUrl());
        assertEquals(true, link.partial());
        assertEquals(java.util.List.of("incomplete"), link.warnings());
        assertThrows(SatusehatException.class, () -> SatusehatClient.nationalEmrLinkFrom(JSON.readTree("{\"success\": false}")));
    }

    @Test
    void consentRequiredIsReadFromTheCodeOfA403() {
        String body = "{\"success\":false,\"code\":403,\"message\":\"anything\",\"data\":{\"code\":\"CONSENT_REQUIRED\"}}";

        assertEquals(true, SatusehatClient.consentRequired(SatusehatException.permanent("HTTP 403: " + body)));
        assertEquals(false, SatusehatClient.consentRequired(SatusehatException.permanent("HTTP 400: " + body)));
        assertEquals(false, SatusehatClient.consentRequired(SatusehatException.permanent("HTTP 403: {\"message\":\"consent required\"}")));
    }

    @Test
    void aResponseWithoutVerificationUrlIsAFailure() {
        assertThrows(SatusehatException.class,
                () -> SatusehatClient.consentLinkFrom(JSON.readTree("{\"success\": false}")));
    }

    @Test
    void stagingIsUsedOnlyWhenBothCredentialsAreSet() {
        assertEquals("http://mock", SatusehatClient.defaultHost("http://mock", "id", ""));
        assertEquals("http://mock", SatusehatClient.defaultHost("http://mock", "", "secret"));
        assertEquals("https://api-satusehat-stg.dto.kemkes.go.id", SatusehatClient.defaultHost("http://mock", "id", "secret"));
    }
}
