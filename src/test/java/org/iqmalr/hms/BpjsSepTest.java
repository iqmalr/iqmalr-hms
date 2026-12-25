package org.iqmalr.hms;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BpjsSepTest extends ConcurrencyTestSupport {
    static final List<String> CALLS = new CopyOnWriteArrayList<>();
    static final HttpServer BPJS = start();

    @DynamicPropertySource
    static void bpjs(DynamicPropertyRegistry registry) {
        registry.add("iqmalrhms.bpjs.base-url", () -> "http://127.0.0.1:" + BPJS.getAddress().getPort());
    }

    @Test
    void aSepIsIssuedOnceForAnActiveParticipantAndBlocksCancellationUntilDeleted() throws Exception {
        ensureIcd10();
        Clinic clinic = newClinic(5);
        String patient = bpjsPatient(clinic, "0001234567890");
        assertTrue(get(200, "/api/v1/patients/" + patient + "/bpjs-eligibility", clinic.registration()).path("active").asBoolean());
        String encounter = register(clinic, patient);
        String sep = "/api/v1/encounters/" + encounter + "/sep";

        post(403, sep, clinic.doctor(), Map.of("diagnosisCode", "J06.9"));
        post(400, sep, clinic.registration(), Map.of("diagnosisCode", "XXX"));
        assertEquals("SEP-1", post(201, sep, clinic.registration(), Map.of("diagnosisCode", "J06.9")).path("sepNumber").asString());
        post(409, sep, clinic.registration(), Map.of("diagnosisCode", "J06.9"));
        String cancel = "/api/v1/encounters/" + encounter + "/cancel";
        post(409, cancel, clinic.registration(), Map.of("reason", "Left"));
        call(200, HttpMethod.DELETE, sep, clinic.registration(), null);
        post(200, cancel, clinic.registration(), Map.of("reason", "Left"));

        assertEquals(1, CALLS.stream().filter(call -> call.startsWith("POST /SEP/2.0/insert")
                && call.contains("\"jnsPelayanan\":\"2\"") && call.contains("\"diagAwal\":\"J06.9\"")).count(), CALLS.toString());
        assertEquals(1, CALLS.stream().filter(call -> call.startsWith("DELETE /SEP/2.0/delete") && call.contains("SEP-1")).count());

        String inactive = register(clinic, bpjsPatient(clinic, "9999999999999"));
        post(409, "/api/v1/encounters/" + inactive + "/sep", clinic.registration(), Map.of("diagnosisCode", "J06.9"));
        String unknown = register(clinic, bpjsPatient(clinic, "0000000000000"));
        post(422, "/api/v1/encounters/" + unknown + "/sep", clinic.registration(), Map.of("diagnosisCode", "J06.9"));
        get(409, "/api/v1/patients/" + newPatient(clinic) + "/bpjs-eligibility", clinic.registration());
    }

    private String bpjsPatient(Clinic clinic, String cardNumber) throws Exception {
        Map<String, Object> body = new HashMap<>(patientBody());
        body.put("payerType", "BPJS");
        body.put("bpjsNumber", cardNumber);
        return post(201, "/api/v1/patients", clinic.registration(), body).path("id").asString();
    }

    private String register(Clinic clinic, String patient) throws Exception {
        return post(201, "/api/v1/encounters", clinic.registration(), Map.of(
                "patientId", patient, "scheduleId", clinic.scheduleId(), "visitDate", java.time.LocalDate.now(ZONE).toString()))
                .path("id").asString();
    }

    private static HttpServer start() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.createContext("/", exchange -> {
                String path = exchange.getRequestURI().getPath();
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                CALLS.add(exchange.getRequestMethod() + " " + path + " " + body);
                String status = path.contains("9999999999999") ? "1" : "0";
                String reply = path.contains("0000000000000")
                        ? "{\"metaData\":{\"code\":\"201\",\"message\":\"Peserta tidak ditemukan\"},\"response\":null}"
                        : "{\"metaData\":{\"code\":\"200\",\"message\":\"OK\"},\"response\":{\"sep\":{\"noSep\":\"SEP-1\"},"
                        + "\"peserta\":{\"nama\":\"DUMMY\",\"statusPeserta\":{\"kode\":\"" + status + "\"},\"hakKelas\":{\"kode\":\"3\"}}}}";
                byte[] bytes = reply.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
