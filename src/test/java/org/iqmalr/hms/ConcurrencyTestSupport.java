package org.iqmalr.hms;

import org.iqmalr.hms.service.CryptoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
abstract class ConcurrencyTestSupport {
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17");
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7").withExposedPorts(6379);

    static final SatusehatStub SATUSEHAT = new SatusehatStub();

    static {
        POSTGRES.start();
        REDIS.start();
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        r.add("spring.datasource.username", POSTGRES::getUsername);
        r.add("spring.datasource.password", POSTGRES::getPassword);
        r.add("spring.data.redis.host", REDIS::getHost);
        r.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        r.add("iqmalrhms.satusehat.poll-interval-ms", () -> "3600000");
        r.add("iqmalrhms.satusehat.auth-url", SATUSEHAT::authUrl);
        r.add("iqmalrhms.satusehat.base-url", SATUSEHAT::baseUrl);
        r.add("iqmalrhms.satusehat.rme-base-url", SATUSEHAT::rmeUrl);
    }

    static final String PASSWORD = "password-12345";
    static final ZoneId ZONE = ZoneId.of("Asia/Jakarta");
    static final AtomicInteger SEQUENCE = new AtomicInteger();

    record Clinic(String facilityId, String admin, String registration, String nurse, String doctor,
                  String pharmacist, String cashier, String scheduleId, String departmentId) {
    }

    @Autowired MockMvc mvc;
    @Autowired JsonMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired CryptoService crypto;

    MvcResult send(HttpMethod method, String path, String token, Object body) throws Exception {
        MockHttpServletRequestBuilder builder = request(method, path);
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return mvc.perform(builder).andReturn();
    }

    int statusOf(HttpMethod method, String path, String token, Object body) throws Exception {
        return send(method, path, token, body).getResponse().getStatus();
    }

    JsonNode call(int expectedStatus, HttpMethod method, String path, String token, Object body) throws Exception {
        MvcResult result = send(method, path, token, body);
        String content = result.getResponse().getContentAsString();
        assertEquals(expectedStatus, result.getResponse().getStatus(), method + " " + path + " -> " + content);
        return json.readTree(content).path("data");
    }

    JsonNode post(int expectedStatus, String path, String token, Object body) throws Exception {
        return call(expectedStatus, HttpMethod.POST, path, token, body);
    }

    JsonNode put(int expectedStatus, String path, String token, Object body) throws Exception {
        return call(expectedStatus, HttpMethod.PUT, path, token, body);
    }

    JsonNode get(int expectedStatus, String path, String token) throws Exception {
        return call(expectedStatus, HttpMethod.GET, path, token, null);
    }

    String login(String username) throws Exception {
        return post(200, "/api/v1/auth/login", null, Map.of("username", username, "password", PASSWORD))
                .path("accessToken").asString();
    }

    List<Integer> inParallel(List<Callable<Integer>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (Callable<Integer> task : tasks) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return task.call();
                }));
            }
            ready.await();
            start.countDown();
            List<Integer> results = new ArrayList<>();
            for (Future<Integer> future : futures) {
                results.add(future.get());
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    static long count(List<Integer> statuses, int status) {
        return statuses.stream().filter(value -> value == status).count();
    }

    Clinic newClinic(int quota) throws Exception {
        int id = SEQUENCE.incrementAndGet();
        String adminLogin = post(200, "/api/v1/auth/login", null, Map.of("username", "admin", "password", "admin12345"))
                .path("accessToken").asString();
        String facilityId = post(201, "/api/v1/facilities", adminLogin, Map.of("name", "Clinic " + id)).path("id").asString();
        String admin = post(200, "/api/v1/auth/switch-facility", adminLogin, Map.of("facilityId", facilityId))
                .path("accessToken").asString();

        createUser(admin, "reg" + id, "REGISTRATION", facilityId);
        createUser(admin, "nurse" + id, "NURSE", facilityId);
        String doctorUserId = createUser(admin, "doctor" + id, "DOCTOR", facilityId);
        createUser(admin, "pharmacist" + id, "PHARMACIST", facilityId);
        createUser(admin, "cashier" + id, "CASHIER", facilityId);

        String departmentId = post(201, "/api/v1/departments", admin, Map.of("name", "General " + id)).path("id").asString();
        String practitionerId = post(201, "/api/v1/practitioners", admin, Map.of(
                "name", "dr. Test " + id, "type", "DOCTOR", "userId", doctorUserId)).path("id").asString();
        LocalDate today = LocalDate.now(ZONE);
        String scheduleId = post(201, "/api/v1/practice-schedules", admin, Map.of(
                "practitionerId", practitionerId, "departmentId", departmentId, "dayOfWeek", today.getDayOfWeek().name(),
                "startTime", "00:00:00", "endTime", "23:59:00", "quota", quota)).path("id").asString();
        post(201, "/api/v1/services", admin, Map.of("name", "Registration fee", "category", "REGISTRATION", "price", 10000));

        return new Clinic(facilityId, admin, login("reg" + id), login("nurse" + id), login("doctor" + id),
                login("pharmacist" + id), login("cashier" + id), scheduleId, departmentId);
    }

    String createUser(String admin, String username, String role, String facilityId) throws Exception {
        return post(201, "/api/v1/users", admin, Map.of(
                "username", username, "password", PASSWORD, "roles", List.of(role), "facilityIds", List.of(facilityId)))
                .path("id").asString();
    }

    Map<String, Object> patientBody() {
        int id = SEQUENCE.incrementAndGet();
        return Map.of("fullName", "Patient " + id, "birthDate", "1990-01-01", "sex", "MALE", "payerType", "SELF_PAY");
    }

    String newPatient(Clinic clinic) throws Exception {
        return post(201, "/api/v1/patients", clinic.registration(), patientBody()).path("id").asString();
    }

    void giveCredentials(Clinic clinic, String clientId) {
        jdbc.update("""
                UPDATE m_facility SET satusehat_organization_id = ?, satusehat_client_id = ?, satusehat_client_secret_encrypted = ?
                WHERE id = ?::uuid""", "org-" + clientId, clientId, crypto.encrypt("secret-" + clientId), clinic.facilityId());
        jdbc.update("UPDATE m_department SET satusehat_location_id = 'loc-1' WHERE id = ?::uuid", clinic.departmentId());
        jdbc.update("""
                UPDATE m_practitioner SET satusehat_practitioner_id = 'prac-1'
                WHERE id = (SELECT practitioner_id FROM m_practice_schedule WHERE id = ?::uuid)""", clinic.scheduleId());
    }

    String patientWithNik(Clinic clinic) throws Exception {
        Map<String, Object> body = new HashMap<>(patientBody());
        body.put("nik", "%016d".formatted(3_300_000_000_000_000L + SEQUENCE.incrementAndGet()));
        return post(201, "/api/v1/patients", clinic.registration(), body).path("id").asString();
    }

    Map<String, Object> visitBody(Clinic clinic, String patientId) {
        return Map.of("patientId", patientId, "scheduleId", clinic.scheduleId(),
                "visitDate", LocalDate.now(ZONE).toString());
    }

    String stockedMedicine(Clinic clinic, int price, int quantity) throws Exception {
        String medicine = post(201, "/api/v1/medicines", clinic.pharmacist(),
                Map.of("name", "Medicine " + SEQUENCE.incrementAndGet(), "unit", "tablet")).path("id").asString();
        put(200, "/api/v1/medicines/" + medicine + "/price", clinic.pharmacist(), Map.of("price", price));
        post(201, "/api/v1/stock/receive", clinic.pharmacist(), Map.of(
                "medicineId", medicine, "batchNumber", "B-" + SEQUENCE.incrementAndGet(),
                "expiryDate", LocalDate.now(ZONE).plusDays(60).toString(), "quantity", quantity));
        return medicine;
    }

    void ensureIcd10() {
        jdbc.update("INSERT INTO m_icd10 (code, description) VALUES ('J06.9', 'Acute upper respiratory infection') ON CONFLICT DO NOTHING");
    }

    Map<String, Object> noteBody() {
        return Map.of("subjective", "Cough", "assessment", "URI",
                "diagnoses", List.of(Map.of("icd10Code", "J06.9", "primary", true)), "procedures", List.of());
    }

    String newEncounter(Clinic clinic) throws Exception {
        return newEncounter(clinic, newPatient(clinic));
    }

    String newEncounter(Clinic clinic, String patientId) throws Exception {
        return post(201, "/api/v1/encounters", clinic.registration(), visitBody(clinic, patientId)).path("id").asString();
    }

    String encounterInConsultation(Clinic clinic) throws Exception {
        return encounterInConsultation(clinic, newPatient(clinic));
    }

    String encounterInConsultation(Clinic clinic, String patientId) throws Exception {
        String encounterId = newEncounter(clinic, patientId);
        post(200, "/api/v1/encounters/" + encounterId + "/check-in", clinic.nurse(), null);
        post(200, "/api/v1/encounters/" + encounterId + "/call", clinic.doctor(), null);
        return encounterId;
    }

    String encounterInBilling(Clinic clinic) throws Exception {
        return encounterInBilling(clinic, newPatient(clinic));
    }

    String encounterInBilling(Clinic clinic, String patientId) throws Exception {
        ensureIcd10();
        String encounterId = encounterInConsultation(clinic, patientId);
        put(200, "/api/v1/encounters/" + encounterId + "/note", clinic.doctor(), noteBody());
        post(200, "/api/v1/encounters/" + encounterId + "/note/sign", clinic.doctor(), null);
        return encounterId;
    }

    String completedEncounter(Clinic clinic) throws Exception {
        return completedEncounter(clinic, newPatient(clinic));
    }

    String completedEncounter(Clinic clinic, String patientId) throws Exception {
        String encounterId = encounterInBilling(clinic, patientId);
        JsonNode invoice = invoiceOf(clinic, encounterId).path("invoice");
        post(201, "/api/v1/invoices/" + invoice.path("id").asString() + "/payments", clinic.cashier(),
                Map.of("amount", invoice.path("totalAmount").asLong(), "method", "CASH"));
        return encounterId;
    }

    JsonNode invoiceOf(Clinic clinic, String encounterId) throws Exception {
        return get(200, "/api/v1/encounters/" + encounterId + "/invoice", clinic.cashier());
    }

    String stateOf(Clinic clinic, String encounterId) throws Exception {
        return get(200, "/api/v1/encounters/" + encounterId, clinic.doctor()).path("status").asString();
    }

    String encounterInPharmacy(Clinic clinic, String medicineId, int quantity) throws Exception {
        ensureIcd10();
        String patientId = newPatient(clinic);
        String encounterId = post(201, "/api/v1/encounters", clinic.registration(), visitBody(clinic, patientId)).path("id").asString();
        String base = "/api/v1/encounters/" + encounterId;
        post(200, base + "/check-in", clinic.nurse(), null);
        post(200, base + "/call", clinic.doctor(), null);
        put(200, base + "/note", clinic.doctor(), noteBody());
        put(200, base + "/prescription", clinic.doctor(), Map.of("items", List.of(Map.of(
                "medicineId", medicineId, "quantity", quantity, "instructions", "3x1"))));
        post(200, base + "/note/sign", clinic.doctor(), null);
        assertEquals("PHARMACY", get(200, base, clinic.doctor()).path("status").asString());
        return encounterId;
    }
}
