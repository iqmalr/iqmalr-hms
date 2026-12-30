package org.iqmalr.hms;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

final class SatusehatStub {
    record Call(String method, String path, String clientId, String body) {
    }

    static final String TOKEN_PATH = "/oauth2/v1/accesstoken";
    static final String BASE_PATH = "/fhir-r4/v1";
    static final String RME_PATH = "/ssrme/v2/ntl";
    private static final String CONSENT_LINK = """
            {"success":true,"data":{"status":"PENDING","verificationUrl":"https://example.test/consent",
            "expiredAt":"2026-12-19T02:07:24.431244876Z"}}""";

    private static final String CONSENT_REQUIRED = """
            {"success":false,"code":403,"message":"consent required","data":{"code":"CONSENT_REQUIRED"}}""";
    private static final String NATIONAL_EMR = """
            {"success":true,"data":{"consentId":"a6d80326-8cf5-49fa-b9ec-d1c0e18116e1","expiredAt":"2026-08-12T11:31:10Z",
            "partial":true,"shlinkUrl":"https://example.test/emr","warnings":["incomplete"]}}""";

    private static final String IHS_BUNDLE = """
            {"resourceType":"Bundle","entry":[{"resource":{"identifier":[
            {"system":"https://fhir.kemkes.go.id/id/ihs-number","value":"P02478375538"}]}}]}""";
    private static final String OPERATION_OUTCOME = """
            {"resourceType":"OperationOutcome","issue":[{"severity":"error","code":"invalid","details":{"text":"invalid payload"}}]}""";

    private final HttpServer server;
    private final List<Call> calls = new CopyOnWriteArrayList<>();
    private final AtomicInteger tokensIssued = new AtomicInteger();
    private final AtomicInteger unauthorizedResponses = new AtomicInteger();
    private volatile int failWithStatus;
    private volatile boolean consentGranted;

    SatusehatStub() {
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        server.createContext("/", this::handle);
        server.start();
    }

    String authUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/oauth2/v1";
    }

    String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + BASE_PATH;
    }

    String rmeUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + RME_PATH;
    }

    void reset() {
        calls.clear();
        failWithStatus = 0;
        consentGranted = false;
        unauthorizedResponses.set(0);
    }

    void failResourceCallsWith(int status) {
        failWithStatus = status;
    }

    void grantConsent() {
        consentGranted = true;
    }

    void recover() {
        failWithStatus = 0;
    }

    void rejectNextResourceCalls(int times) {
        unauthorizedResponses.set(times);
    }

    long count(String method, String pathSuffix) {
        return calls.stream().filter(call -> call.method().equals(method) && call.path().endsWith(pathSuffix)).count();
    }

    long resourceCalls() {
        return calls.stream().filter(call -> !call.path().equals(TOKEN_PATH)).count();
    }

    List<Call> calls() {
        return List.copyOf(calls);
    }

    List<String> clientIdsSeenAtTokenEndpoint() {
        return calls.stream().filter(call -> call.path().equals(TOKEN_PATH)).map(Call::clientId).toList();
    }

    private void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        if (path.equals(TOKEN_PATH)) {
            calls.add(new Call(method, path, formValue(body, "client_id"), body));
            reply(exchange, 200, "{\"access_token\":\"token-%d\",\"expires_in\":3599}".formatted(tokensIssued.incrementAndGet()));
            return;
        }
        calls.add(new Call(method, path, null, body));
        if (unauthorizedResponses.getAndUpdate(left -> Math.max(0, left - 1)) > 0) {
            reply(exchange, 401, "{\"resourceType\":\"OperationOutcome\"}");
        } else if (failWithStatus != 0) {
            reply(exchange, failWithStatus, OPERATION_OUTCOME);
        } else if (method.equals("GET")) {
            reply(exchange, 200, IHS_BUNDLE);
        } else if (path.equals(RME_PATH + "/chl")) {
            reply(exchange, 200, CONSENT_LINK);
        } else if (path.equals(RME_PATH + "/shl")) {
            reply(exchange, consentGranted ? 200 : 403, consentGranted ? NATIONAL_EMR : CONSENT_REQUIRED);
        } else if (method.equals("POST")) {
            String type = path.substring(path.lastIndexOf('/') + 1);
            reply(exchange, 201, "{\"resourceType\":\"%s\",\"id\":\"%s\"}".formatted(type, UUID.randomUUID()));
        } else {
            reply(exchange, 200, "{}");
        }
    }

    private static String formValue(String form, String name) {
        for (String pair : form.split("&")) {
            String[] parts = pair.split("=", 2);
            if (parts[0].equals(name) && parts.length == 2) {
                return URLDecoder.decode(parts[1], StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    private static void reply(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
