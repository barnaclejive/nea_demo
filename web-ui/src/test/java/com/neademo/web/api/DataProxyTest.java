package com.neademo.web.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The real ApiClient and the /ui/data proxy against a small stand-in for api-service: an
 * HTTP server in this test that records what it was asked and answers like the API would.
 */
@SpringBootTest
@AutoConfigureMockMvc
class DataProxyTest {

    /** One request the stand-in API received. */
    record Received(String method, URI uri, String apiKey) {
    }

    static final List<Received> received = new CopyOnWriteArrayList<>();
    static final HttpServer fakeApi = startFakeApi();

    @Autowired
    MockMvc mvc;

    @Autowired
    ApiClient api;

    @DynamicPropertySource
    static void pointWebsiteAtFakeApi(DynamicPropertyRegistry registry) {
        registry.add("app.api.base-url", () -> "http://localhost:" + fakeApi.getAddress().getPort());
    }

    @BeforeEach
    void forgetEarlierRequests() {
        received.clear();
    }

    @AfterAll
    static void stopFakeApi() {
        fakeApi.stop(0);
    }

    // ---- /ui/data proxy ----

    @Test
    void requiresLogin() throws Exception {
        mvc.perform(get("/ui/data/fleet/status"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        assertThat(received).isEmpty();
    }

    @Test
    void forwardsPathAndQueryAndAddsTheApiKey() throws Exception {
        mvc.perform(get("/ui/data/turbines/TURB014/series?from=2026-06-01T00:00:00Z&to=2026-06-02T00:00:00Z&maxPoints=600")
                        .with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("application/json")))
                .andExpect(content().json("{\"points\": []}"));

        // Exactly one request: the proxy does not also look up the fleet status as pages do.
        assertThat(received).hasSize(1);
        Received request = received.getFirst();
        assertThat(request.uri().getRawPath()).isEqualTo("/api/v1/turbines/TURB014/series");
        assertThat(request.uri().getRawQuery()).isEqualTo("from=2026-06-01T00:00:00Z&to=2026-06-02T00:00:00Z&maxPoints=600");
        assertThat(request.apiKey()).isEqualTo("dev-web-ui-api-key");
    }

    @Test
    void passesOnDownloadsWithTheirHeaders() throws Exception {
        mvc.perform(get("/ui/data/anomalies.csv?from=a&to=b").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("text/csv")))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"anomalies.csv\""))
                .andExpect(content().string("id,type\n1,PITCH_SPIKE\n"));
    }

    @Test
    void passesOnTheApisErrors() throws Exception {
        mvc.perform(get("/ui/data/turbines/NOPE").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isNotFound())
                .andExpect(content().json("{\"error\": \"NOT_FOUND\"}"));
    }

    @Test
    void rejectsOtherMethods() throws Exception {
        mvc.perform(post("/ui/data/anomalies").with(csrf()).with(user("admin").roles("ADMIN")))
                .andExpect(status().isMethodNotAllowed());
        mvc.perform(delete("/ui/data/anomalies").with(csrf()).with(user("admin").roles("ADMIN")))
                .andExpect(status().isMethodNotAllowed());

        assertThat(received).isEmpty();
    }

    @Test
    void rejectsPathsThatClimbOutOfTheApi() throws Exception {
        // Called directly as well, because Spring Security's firewall already refuses most such URLs.
        for (String path : List.of("/ui/data/../actuator/health", "/ui/data/farms/..", "/ui/data/%2e%2e/actuator")) {
            mvc.perform(get(URI.create(path)).with(user("admin").roles("ADMIN")))
                    .andExpect(status().is4xxClientError());
        }

        assertThat(received).isEmpty();
    }

    // ---- ApiClient ----

    @Test
    void typedGetEncodesParametersAndSkipsNulls() {
        Map<String, Object> query = new java.util.LinkedHashMap<>();
        query.put("from", "2026-06-01T00:00:00Z");
        query.put("cursor", "a b&c");
        query.put("farm", null);

        Map<String, Object> body = api.get("/anomalies", query, new ParameterizedTypeReference<>() { });

        assertThat(body).containsKey("items");
        assertThat(received.getFirst().uri().getRawQuery()).isEqualTo("from=2026-06-01T00%3A00%3A00Z&cursor=a%20b%26c");
        assertThat(received.getFirst().apiKey()).isEqualTo("dev-web-ui-api-key");
    }

    @Test
    void typedGetThrowsApiExceptionWithTheStatus() {
        assertThatThrownBy(() -> api.get("/turbines/NOPE", null, Map.class))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.status()).isEqualTo(404);
                    assertThat(e.notFound()).isTrue();
                });
    }

    @Test
    void fleetStatusIsRead() {
        FleetStatus status = api.fleetStatus();

        assertThat(status.available()).isTrue();
        assertThat(status.hasData()).isTrue();
        assertThat(status.dataThrough()).isEqualTo("2026-06-29T23:55:00Z");
        assertThat(status.turbineCount()).isEqualTo(316);
        assertThat(status.reportingTurbines()).isEqualTo(309);
        assertThat(status.thresholds().gearboxTempC()).isEqualTo(105);
    }

    private static HttpServer startFakeApi() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/", DataProxyTest::answer);
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void answer(HttpExchange exchange) throws IOException {
        URI uri = exchange.getRequestURI();
        received.add(new Received(exchange.getRequestMethod(), uri, exchange.getRequestHeaders().getFirst("X-API-Key")));

        int status = 200;
        String type = "application/json";
        String body;
        switch (uri.getPath()) {
            case "/api/v1/fleet/status" -> body = """
                    {"dataThrough": "2026-06-29T23:55:00Z", "dataFrom": "2026-04-01T00:00:00Z", "farmCount": 10,
                     "turbineCount": 316, "reportingTurbines": 309, "somethingNew": true,
                     "thresholds": {"gearboxTempC": 105, "pitchDeg": 20, "zeroOutputMinWindMs": 6}}""";
            case "/api/v1/turbines/TURB014/series" -> body = "{\"points\": []}";
            case "/api/v1/anomalies" -> body = "{\"items\": [], \"nextCursor\": null}";
            case "/api/v1/anomalies.csv" -> {
                type = "text/csv";
                exchange.getResponseHeaders().add("Content-Disposition", "attachment; filename=\"anomalies.csv\"");
                body = "id,type\n1,PITCH_SPIKE\n";
            }
            default -> {
                status = 404;
                body = "{\"error\": \"NOT_FOUND\", \"message\": \"No such thing\"}";
            }
        }
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", type);
        exchange.sendResponseHeaders(status, bytes.length);
        try (var out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
