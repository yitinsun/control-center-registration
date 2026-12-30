package com.yitinsun.registration.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BrownfieldPathsTest {

    @LocalServerPort
    private int port;

    private HttpClient client;

    @BeforeEach
    void setUp() {
        client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
    }

    @Test
    void swaggerDocumentsExistingApiAndHidesActuator() throws Exception {
        HttpResponse<String> docs = get("/v3/api-docs");
        assertEquals(200, docs.statusCode());
        assertTrue(docs.body().contains("/api/v1/auth/register"));
        assertTrue(docs.body().contains("/api/v1/auth/login"));
        assertTrue(docs.body().contains("/api/v1/control-center/me"));
        assertFalse(docs.body().contains("/actuator"));
        assertFalse(docs.body().toLowerCase().contains("password-reset"));
        assertFalse(docs.body().toLowerCase().contains("oauth"));

        HttpResponse<String> swaggerConfig = get("/v3/api-docs/swagger-config");
        assertEquals(200, swaggerConfig.statusCode());

        HttpResponse<String> swaggerUi = get("/swagger-ui.html");
        assertEquals(200, swaggerUi.statusCode());
    }

    @Test
    void unknownAndActuatorEnvStayClosed() throws Exception {
        assertEquals(404, get("/api/v1/unknown").statusCode());
        assertEquals(404, get("/actuator/env").statusCode());
        assertEquals(404, get("/api/v1/auth/password-reset").statusCode());
    }

    private HttpResponse<String> get(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
