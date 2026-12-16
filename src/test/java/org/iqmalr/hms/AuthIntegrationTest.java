package org.iqmalr.hms;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthIntegrationTest {
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17");
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7").withExposedPorts(6379);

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
    }

    // Any path behind the filter chain: 401 when not authenticated, 404 (no such route) when authenticated.
    static final String PROTECTED = "/api/v1/anything";

    @Autowired MockMvc mvc;
    @Autowired JsonMapper json;
    @Value("${iqmalrhms.secret-key}") String secret;

    MvcResult login(String ip, String username, String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/login")
                .with(r -> {
                    r.setRemoteAddr(ip);
                    return r;
                })
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password))).andReturn();
    }

    String adminToken() throws Exception {
        MvcResult r = login("10.0.0.1", "admin", "admin12345");
        assertEquals(200, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        return json.readTree(r.getResponse().getContentAsString()).at("/data/accessToken").asString();
    }

    int status(MockHttpServletRequestBuilder b, String token) throws Exception {
        if (token != null) {
            b.header("Authorization", "Bearer " + token);
        }
        return mvc.perform(b).andReturn().getResponse().getStatus();
    }

    @Test
    void loginOk_wrongPasswordAndUnknownUserGiveSameMessage() throws Exception {
        assertFalse(adminToken().isBlank());
        MvcResult wrong = login("10.0.0.2", "admin", "wrong-pass");
        MvcResult unknown = login("10.0.0.2", "ghost-user", "wrong-pass");
        assertEquals(401, wrong.getResponse().getStatus());
        assertEquals(401, unknown.getResponse().getStatus());
        assertTrue(wrong.getResponse().getContentAsString().contains("Invalid credentials"));
        assertEquals(wrong.getResponse().getContentAsString(), unknown.getResponse().getContentAsString());
        assertEquals(400, login("10.0.0.2", "", "").getResponse().getStatus());
    }

    @Test
    void protectedEndpoints_401WithoutValidToken() throws Exception {
        MvcResult none = mvc.perform(get(PROTECTED)).andReturn();
        assertEquals(401, none.getResponse().getStatus());
        // body uses the same CommonResponse shape as every other error
        assertEquals(401, json.readTree(none.getResponse().getContentAsString()).get("statusCode").asInt());
        assertEquals(401, status(get(PROTECTED), "garbage.token.value"));
        String expired = JWT.create().withSubject("admin")
                .withExpiresAt(new Date(System.currentTimeMillis() - 60_000)).sign(Algorithm.HMAC512(secret));
        assertEquals(401, status(get(PROTECTED), expired));
        assertEquals(404, status(get(PROTECTED), adminToken()));
    }

    @Test
    void loggedOutTokenIsRejected_andResponseDoesNotEchoToken() throws Exception {
        String token = adminToken();
        assertEquals(404, status(get(PROTECTED), token));
        MvcResult out = mvc.perform(post("/api/v1/auth/logout").header("Authorization", "Bearer " + token)).andReturn();
        assertEquals(200, out.getResponse().getStatus());
        assertFalse(out.getResponse().getContentAsString().contains(token));
        assertEquals(401, status(get(PROTECTED), token));
        assertEquals(401, status(post("/api/v1/auth/logout"), null));
    }

    @Test
    void failedLoginsAreRateLimited() throws Exception {
        int last = 0;
        for (int i = 0; i < 6; i++) {
            last = login("203.0.113.77", "admin", "bad-password").getResponse().getStatus();
        }
        assertEquals(429, last);
    }
}
