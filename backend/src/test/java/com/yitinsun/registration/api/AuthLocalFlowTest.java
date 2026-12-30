package com.yitinsun.registration.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.yitinsun.registration.domain.AuthEventType;
import com.yitinsun.registration.persistence.AuthAuditLogRepository;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuthLocalFlowTest {

    @LocalServerPort
    private int port;

    @Autowired
    private AuthAuditLogRepository auditLogs;

    private HttpClient client;

    @BeforeEach
    void setUp() {
        client = HttpClient.newHttpClient();
    }

    @Test
    void csrfRegisterLoginMeRefreshReuseLogoutAndGuards() throws Exception {
        CookieJar cookies = new CookieJar();
        HttpResponse<String> csrf = get("/api/v1/auth/csrf", cookies, null);
        assertEquals(204, csrf.statusCode());
        assertNotNull(cookies.csrf);
        assertTrue(csrf.headers().allValues("set-cookie").stream()
                .anyMatch(value -> value.startsWith("XSRF-TOKEN=")));

        String email = "flow-" + UUID.randomUUID() + "@example.com";
        String username = "flow" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String registerBody = """
                {"fullName":"Ada Lovelace","username":"%s","email":"%s","password":"twelve-chars!"}
                """.formatted(username, email);
        HttpResponse<String> registered = post("/api/v1/auth/register", registerBody, cookies, null);
        assertEquals(201, registered.statusCode());
        assertTrue(registered.body().contains("accessToken"));
        assertFalse(registered.body().contains(cookies.refresh));
        assertNotNull(cookies.refresh);
        assertTrue(registered.headers().allValues("set-cookie").stream()
                .anyMatch(value -> value.contains("cc_refresh_token=") && value.toLowerCase().contains("httponly")));

        HttpResponse<String> duplicate = post("/api/v1/auth/register", registerBody, cookies, null);
        assertEquals(409, duplicate.statusCode());
        assertTrue(duplicate.body().contains("Email or username is already registered"));

        HttpResponse<String> login = post(
                "/api/v1/auth/login",
                "{\"email\":\"" + email + "\",\"password\":\"twelve-chars!\"}",
                cookies,
                null);
        assertEquals(200, login.statusCode());
        String access = extract(login.body(), "accessToken");

        HttpResponse<String> badLogin = post(
                "/api/v1/auth/login",
                "{\"email\":\"" + email + "\",\"password\":\"wrong-password\"}",
                cookies,
                null);
        assertEquals(401, badLogin.statusCode());
        assertTrue(badLogin.body().contains("Authentication failed"));
        assertFalse(badLogin.body().toLowerCase().contains("exist"));

        HttpResponse<String> me = get("/api/v1/control-center/me", cookies, access);
        assertEquals(200, me.statusCode());
        assertTrue(me.body().contains(email));

        HttpResponse<String> meAnon = get("/api/v1/control-center/me", cookies, null);
        assertEquals(401, meAnon.statusCode());

        String previousRefresh = cookies.refresh;
        HttpResponse<String> refreshed = post("/api/v1/auth/refresh", "", cookies, null);
        assertEquals(200, refreshed.statusCode());
        assertNotNull(cookies.refresh);
        assertFalse(previousRefresh.equals(cookies.refresh));

        CookieJar replay = cookies.copy();
        replay.refresh = previousRefresh;
        HttpResponse<String> reused = post("/api/v1/auth/refresh", "", replay, null);
        assertEquals(401, reused.statusCode());
        assertTrue(auditLogs.findByEventType(AuthEventType.TOKEN_REUSE_DETECTED).size() >= 1);

        HttpResponse<String> loginAgain = post(
                "/api/v1/auth/login",
                "{\"email\":\"" + email + "\",\"password\":\"twelve-chars!\"}",
                cookies,
                null);
        assertEquals(200, loginAgain.statusCode());
        HttpResponse<String> logout = post("/api/v1/auth/logout", "", cookies, null);
        assertEquals(204, logout.statusCode());
        HttpResponse<String> afterLogout = post("/api/v1/auth/refresh", "", cookies, null);
        assertEquals(401, afterLogout.statusCode());

        CookieJar noCsrf = new CookieJar();
        noCsrf.csrf = cookies.csrf;
        HttpResponse<String> missingCsrf = postWithoutCsrfHeader(
                "/api/v1/auth/login",
                "{\"email\":\"" + email + "\",\"password\":\"twelve-chars!\"}",
                noCsrf);
        assertEquals(403, missingCsrf.statusCode());

        HttpResponse<String> unknown = get("/api/v1/unknown", cookies, null);
        assertEquals(404, unknown.statusCode());

        HttpResponse<String> live = get("/actuator/health/liveness", cookies, null);
        assertEquals(200, live.statusCode());
        assertFalse(live.body().toLowerCase().contains("cloud sql"));

        HttpResponse<String> ready = get("/actuator/health/readiness", cookies, null);
        assertEquals(200, ready.statusCode());
    }

    private HttpResponse<String> get(String path, CookieJar cookies, String bearer) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path)).GET();
        applyCookies(builder, cookies);
        if (bearer != null) {
            builder.header("Authorization", "Bearer " + bearer);
        }
        HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        cookies.capture(response);
        return response;
    }

    private HttpResponse<String> post(String path, String body, CookieJar cookies, String bearer) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body == null ? "" : body));
        applyCookies(builder, cookies);
        if (cookies.csrf != null) {
            builder.header("X-XSRF-TOKEN", cookies.csrf);
        }
        if (bearer != null) {
            builder.header("Authorization", "Bearer " + bearer);
        }
        HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        cookies.capture(response);
        return response;
    }

    private HttpResponse<String> postWithoutCsrfHeader(String path, String body, CookieJar cookies) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        applyCookies(builder, cookies);
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private void applyCookies(HttpRequest.Builder builder, CookieJar cookies) {
        String header = cookies.header();
        if (!header.isBlank()) {
            builder.header("Cookie", header);
        }
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private static String extract(String json, String field) {
        String needle = "\"" + field + "\":\"";
        int start = json.indexOf(needle);
        if (start < 0) {
            return null;
        }
        int from = start + needle.length();
        int end = json.indexOf('"', from);
        return json.substring(from, end);
    }

    private static final class CookieJar {
        private String csrf;
        private String refresh;

        private void capture(HttpResponse<String> response) {
            List<String> values = response.headers().allValues("set-cookie");
            for (String value : values) {
                if (value.startsWith("XSRF-TOKEN=")) {
                    csrf = cookieValue(value);
                }
                if (value.startsWith("cc_refresh_token=")) {
                    String token = cookieValue(value);
                    refresh = token.isBlank() ? null : token;
                }
            }
        }

        private String header() {
            StringBuilder builder = new StringBuilder();
            if (csrf != null) {
                builder.append("XSRF-TOKEN=").append(csrf);
            }
            if (refresh != null) {
                if (!builder.isEmpty()) {
                    builder.append("; ");
                }
                builder.append("cc_refresh_token=").append(refresh);
            }
            return builder.toString();
        }

        private CookieJar copy() {
            CookieJar copy = new CookieJar();
            copy.csrf = csrf;
            copy.refresh = refresh;
            return copy;
        }

        private static String cookieValue(String setCookie) {
            String pair = setCookie.split(";", 2)[0];
            return pair.substring(pair.indexOf('=') + 1);
        }
    }
}
