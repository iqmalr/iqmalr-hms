package org.iqmalr.hms.client;

import lombok.extern.slf4j.Slf4j;
import org.iqmalr.hms.exception.SatusehatException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

@Slf4j
@Component
public class SatusehatClient {
    public record Credentials(UUID facilityId, String clientId, String clientSecret) {
    }

    public record ConsentLink(String verificationUrl, String status, OffsetDateTime expiredAt) {
    }

    public record NationalEmrLink(String shlinkUrl, boolean partial, List<String> warnings, OffsetDateTime expiredAt) {
    }

    private static final String STAGING_URL = "https://api-satusehat-stg.dto.kemkes.go.id";
    private static final String TOKEN_KEY_PREFIX = "satusehat:token:";
    private static final String NIK_SYSTEM = "https://fhir.kemkes.go.id/id/nik";
    private static final String IHS_SYSTEM = "https://fhir.kemkes.go.id/id/ihs-number";
    private static final long TOKEN_SAFETY_MARGIN_SECONDS = 60;
    private static final long DEFAULT_TOKEN_LIFETIME_SECONDS = 3599;
    private static final int ERROR_BODY_LIMIT = 2000;

    private final RestClient http;
    private final StringRedisTemplate redis;
    private final JsonMapper json;
    private final String authUrl;
    private final String baseUrl;
    private final String rmeBaseUrl;

    public SatusehatClient(StringRedisTemplate redis, JsonMapper json,
                           @Value("${iqmalrhms.satusehat.auth-url:}") String authUrl,
                           @Value("${iqmalrhms.satusehat.base-url:}") String baseUrl,
                           @Value("${iqmalrhms.satusehat.rme-base-url:}") String rmeBaseUrl,
                           @Value("${iqmalrhms.satusehat.mock-url:http://localhost:8089}") String mockUrl,
                           @Value("${iqmalrhms.satusehat.client-id:}") String clientId,
                           @Value("${iqmalrhms.satusehat.client-secret:}") String clientSecret,
                           @Value("${iqmalrhms.satusehat.timeout-ms:10000}") long timeoutMillis) {
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofMillis(timeoutMillis)).build());
        requestFactory.setReadTimeout(Duration.ofMillis(timeoutMillis));
        this.http = RestClient.builder().requestFactory(requestFactory).build();
        this.redis = redis;
        this.json = json;
        String host = defaultHost(mockUrl, clientId, clientSecret);
        this.authUrl = orDefault(authUrl, host + "/oauth2/v1");
        this.baseUrl = orDefault(baseUrl, host + "/fhir-r4/v1");
        this.rmeBaseUrl = orDefault(rmeBaseUrl, host + "/ssrme/v2/ntl");
        log.info("SATUSEHAT endpoint: {}", this.baseUrl);
    }

    static String defaultHost(String mockUrl, String clientId, String clientSecret) {
        return StringUtils.hasText(clientId) && StringUtils.hasText(clientSecret) ? STAGING_URL : mockUrl;
    }

    private static String orDefault(String value, String fallback) {
        return StringUtils.hasText(value) ? value : fallback;
    }

    public String findIhsNumberByNik(Credentials credentials, String nik) {
        JsonNode bundle = withToken(credentials, token -> exchange(HttpMethod.GET,
                baseUrl + "/Patient?identifier={identifier}", token, null, NIK_SYSTEM + "|" + nik));
        return ihsNumberFrom(bundle);
    }

    static String ihsNumberFrom(JsonNode bundle) {
        for (JsonNode entry : bundle.path("entry")) {
            for (JsonNode identifier : entry.path("resource").path("identifier")) {
                String value = identifier.path("value").asString(null);
                if (IHS_SYSTEM.equals(identifier.path("system").asString("")) && value != null && !value.isBlank()) {
                    return value;
                }
            }
        }
        return null;
    }

    public String create(Credentials credentials, String resourceType, Map<String, Object> resource) {
        JsonNode created = withToken(credentials, token -> exchange(HttpMethod.POST, baseUrl + "/" + resourceType, token, resource));
        String id = created.path("id").asString(null);
        if (id == null) {
            throw SatusehatException.temporary("SATUSEHAT accepted " + resourceType + " but returned no id");
        }
        return id;
    }

    public void update(Credentials credentials, String resourceType, String id, Map<String, Object> resource) {
        withToken(credentials, token -> exchange(HttpMethod.PUT, baseUrl + "/" + resourceType + "/" + id, token, resource));
    }

    public ConsentLink createConsentLink(Credentials credentials, Map<String, Object> body) {
        return consentLinkFrom(withToken(credentials, token -> exchange(HttpMethod.POST, rmeBaseUrl + "/chl", token, body)));
    }

    public NationalEmrLink openNationalEmr(Credentials credentials, Map<String, Object> body) {
        return nationalEmrLinkFrom(withToken(credentials, token -> exchange(HttpMethod.POST, rmeBaseUrl + "/shl", token, body)));
    }

    public static boolean consentRequired(SatusehatException e) {
        return e.getMessage().startsWith("HTTP 403: ") && e.getMessage().contains("\"CONSENT_REQUIRED\"");
    }

    static NationalEmrLink nationalEmrLinkFrom(JsonNode response) {
        JsonNode data = response.path("data");
        String url = data.path("shlinkUrl").asString(null);
        if (url == null || url.isBlank()) {
            throw SatusehatException.temporary("SATUSEHAT returned no national EMR link");
        }
        List<String> warnings = new ArrayList<>();
        data.path("warnings").forEach(warning -> warnings.add(warning.isString() ? warning.asString() : warning.toString()));
        String expiredAt = data.path("expiredAt").asString(null);
        return new NationalEmrLink(url, data.path("partial").asBoolean(false), warnings,
                expiredAt == null ? null : OffsetDateTime.parse(expiredAt));
    }

    static ConsentLink consentLinkFrom(JsonNode response) {
        JsonNode data = response.path("data");
        String url = data.path("verificationUrl").asString(null);
        if (url == null || url.isBlank()) {
            throw SatusehatException.temporary("SATUSEHAT returned no verification URL");
        }
        String expiredAt = data.path("expiredAt").asString(null);
        return new ConsentLink(url, data.path("status").asString(null), expiredAt == null ? null : OffsetDateTime.parse(expiredAt));
    }

    private JsonNode withToken(Credentials credentials, Function<String, JsonNode> request) {
        try {
            return request.apply(token(credentials));
        } catch (UnauthorizedException e) {
            redis.delete(TOKEN_KEY_PREFIX + credentials.facilityId());
            try {
                return request.apply(token(credentials));
            } catch (UnauthorizedException again) {
                throw SatusehatException.temporary("SATUSEHAT rejected a fresh access token: " + again.getMessage());
            }
        }
    }

    private String token(Credentials credentials) {
        String key = TOKEN_KEY_PREFIX + credentials.facilityId();
        String cached = redis.opsForValue().get(key);
        if (cached != null) {
            return cached;
        }
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id", credentials.clientId());
        form.add("client_secret", credentials.clientSecret());
        JsonNode response;
        try {
            response = parse(http.post()
                    .uri(authUrl + "/accesstoken?grant_type=client_credentials")
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(String.class));
        } catch (RestClientResponseException e) {
            throw failure(e, e.getStatusCode().is4xxClientError() && e.getStatusCode().value() != 429);
        } catch (ResourceAccessException e) {
            throw SatusehatException.temporary("SATUSEHAT token endpoint unreachable: " + e.getMessage());
        }
        String token = response.path("access_token").asString(null);
        if (token == null) {
            throw SatusehatException.temporary("SATUSEHAT token response has no access_token");
        }
        long lifetime = response.path("expires_in").asLong(DEFAULT_TOKEN_LIFETIME_SECONDS) - TOKEN_SAFETY_MARGIN_SECONDS;
        if (lifetime > 0) {
            redis.opsForValue().set(key, token, Duration.ofSeconds(lifetime));
        }
        return token;
    }

    private JsonNode exchange(HttpMethod method, String uri, String token, Object body, Object... uriVariables) {
        try {
            RestClient.RequestBodySpec request = http.method(method).uri(uri, uriVariables)
                    .header("Authorization", "Bearer " + token)
                    .accept(MediaType.APPLICATION_JSON);
            if (body != null) {
                request.contentType(MediaType.APPLICATION_JSON).body(json.writeValueAsString(body));
            }
            return parse(request.retrieve().body(String.class));
        } catch (RestClientResponseException e) {
            HttpStatusCode status = e.getStatusCode();
            if (status.value() == 401) {
                throw new UnauthorizedException(describe(e));
            }
            throw failure(e, status.is4xxClientError() && status.value() != 429 && status.value() != 408);
        } catch (ResourceAccessException e) {
            throw SatusehatException.temporary("SATUSEHAT unreachable or timed out: " + e.getMessage());
        }
    }

    private JsonNode parse(String body) {
        try {
            return json.readTree(body == null || body.isBlank() ? "{}" : body);
        } catch (RuntimeException e) {
            throw SatusehatException.temporary("SATUSEHAT returned a body that is not JSON");
        }
    }

    private static SatusehatException failure(RestClientResponseException e, boolean permanent) {
        return new SatusehatException(!permanent, describe(e));
    }

    private static String describe(RestClientResponseException e) {
        String body = e.getResponseBodyAsString();
        return "HTTP " + e.getStatusCode().value() + ": " + (body.length() > ERROR_BODY_LIMIT ? body.substring(0, ERROR_BODY_LIMIT) : body);
    }

    private static class UnauthorizedException extends RuntimeException {
        UnauthorizedException(String message) {
            super(message);
        }
    }
}
