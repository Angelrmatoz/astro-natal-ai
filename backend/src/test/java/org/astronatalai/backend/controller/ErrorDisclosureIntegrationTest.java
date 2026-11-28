package org.astronatalai.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.astronatalai.backend.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@ActiveProfiles("dev")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.jwt.secret=test-only-secret-with-at-least-32-bytes",
        "app.jwt.ttl=PT24H",
        "app.jwt.issuer=astro-natal-ai",
        "app.geocoding.url=https://geo.test",
        "app.astro-engine.url=https://engine.test",
        "app.cors.allowed-origins=http://localhost:5173",
        "app.ai.api-key=test-key",
        "app.ai.model=test-model",
        "app.ai.fallback-model=test-fallback-model",
        "app.ai.timeout-seconds=60",
        "app.ai.daily-limit=1000",
        "app.auth.registration-limit=10000",
        "DB_HOST=localhost",
        "DB_PORT=5432",
        "POSTGRES_DB=test",
        "POSTGRES_USER=test",
        "POSTGRES_PASSWORD=test"
})
@TestPropertySource(properties = {
        "spring.web.error.include-stacktrace=never",
        "spring.web.error.include-message=never"
})
@Import({TestcontainersConfiguration.class, ErrorDisclosureIntegrationTest.BoomController.class})
class ErrorDisclosureIntegrationTest {

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @Test
    void unhandledErrorsDoNotExposeTracesOrMessages() throws Exception {
        String token = register();

        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/test/boom"))
                .header("Authorization", "Bearer " + token)
                .GET()
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).doesNotContain("\"trace\"", "internal-secret");
    }

    private String register() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        String body = """
                {"email":"%s","password":"secret12345678","nombre":"Ana"}
                """.formatted(email);
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/api/auth/register"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(201);
        return JsonPath.read(response.body(), "$.token");
    }

    @RestController
    static class BoomController {

        @GetMapping("/test/boom")
        String boom() {
            throw new IllegalStateException("internal-secret");
        }
    }
}
