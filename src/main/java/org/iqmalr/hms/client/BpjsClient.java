package org.iqmalr.hms.client;

import org.iqmalr.hms.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.Map;

@Component
public class BpjsClient {
    private static final String HMAC = "HmacSHA256";

    private final RestClient http;
    private final JsonMapper json;
    private final String baseUrl;
    private final String consId;
    private final String secret;
    private final String userKey;

    public BpjsClient(JsonMapper json,
                      @Value("${iqmalrhms.bpjs.base-url}") String baseUrl,
                      @Value("${iqmalrhms.bpjs.cons-id}") String consId,
                      @Value("${iqmalrhms.bpjs.secret}") String secret,
                      @Value("${iqmalrhms.bpjs.user-key}") String userKey) {
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
        requestFactory.setReadTimeout(Duration.ofSeconds(10));
        this.http = RestClient.builder().requestFactory(requestFactory).build();
        this.json = json;
        this.baseUrl = baseUrl;
        this.consId = consId;
        this.secret = secret;
        this.userKey = userKey;
    }

    public JsonNode participant(String cardNumber, LocalDate serviceDate) {
        return call(HttpMethod.GET, "/Peserta/nokartu/{card}/tglSEP/{date}", null, cardNumber, serviceDate).path("peserta");
    }

    public String insertSep(Map<String, Object> sep) {
        String number = call(HttpMethod.POST, "/SEP/2.0/insert", Map.of("request", Map.of("t_sep", sep)))
                .path("sep").path("noSep").asString("");
        if (number.isBlank()) {
            throw unavailable("BPJS returned no SEP number");
        }
        return number;
    }

    public void deleteSep(String number, String user) {
        call(HttpMethod.DELETE, "/SEP/2.0/delete", Map.of("request", Map.of("t_sep", Map.of("noSep", number, "user", user))));
    }

    private JsonNode call(HttpMethod method, String path, Object body, Object... uriVariables) {
        String timestamp = String.valueOf(Instant.now().getEpochSecond());
        JsonNode reply;
        try {
            RestClient.RequestBodySpec request = http.method(method).uri(baseUrl + path, uriVariables)
                    .header("X-cons-id", consId)
                    .header("X-timestamp", timestamp)
                    .header("X-signature", sign(consId + "&" + timestamp))
                    .header("user_key", userKey);
            if (body != null) {
                request.contentType(MediaType.APPLICATION_JSON).body(json.writeValueAsString(body));
            }
            reply = json.readTree(request.retrieve().body(String.class));
        } catch (RestClientException | JacksonException | IllegalArgumentException e) {
            throw unavailable("BPJS did not answer properly");
        }
        JsonNode metadata = reply.path("metaData");
        if (!"200".equals(metadata.path("code").asString(""))) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "BPJS: " + metadata.path("message").asString("rejected"), null);
        }
        return reply.path("response");
    }

    private String sign(String data) {
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC));
            return Base64.getEncoder().encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ApiException unavailable(String message) {
        return new ApiException(HttpStatus.BAD_GATEWAY, message, null);
    }
}
