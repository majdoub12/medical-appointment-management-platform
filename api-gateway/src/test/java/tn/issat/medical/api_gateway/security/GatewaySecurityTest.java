package tn.issat.medical.api_gateway.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.web.reactive.server.WebTestClient;
import tn.issat.medical.api_gateway.support.TestJwt;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotEquals;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "jwt.secret=" + TestJwt.SECRET_BASE64,
                "eureka.client.enabled=false",
                "spring.cloud.discovery.enabled=false"
        }
)
class GatewaySecurityTest {

    private static final String ALLOWED_ORIGIN = "http://localhost:5173";

    @LocalServerPort
    private int port;

    private WebTestClient client;

    @BeforeEach
    void setUp() {
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    }

    // ---------- authentication ----------

    @Test
    void protectedRoute_withoutToken_isUnauthorized() {
        client.get().uri("/api/appointments/me").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void protectedRoute_withBrokenTokens_isUnauthorized() {
        for (Map.Entry<String, String> token : TestJwt.invalidTokens("PATIENT").entrySet()) {
            client.get().uri("/api/appointments/me")
                    .headers(h -> h.setBearerAuth(token.getValue()))
                    .exchange()
                    .expectStatus().isUnauthorized();
        }
    }

    // ---------- /internal is unreachable from outside ----------

    @Test
    void internal_withoutToken_isUnauthorized() {
        client.post().uri("/internal/slots/x/reserve").exchange().expectStatus().isUnauthorized();
        client.get().uri("/internal/slots/x/reserve").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void internal_withValidToken_isForbidden() {
        for (String role : new String[]{"PATIENT", "MEDECIN"}) {
            client.post().uri("/internal/slots/x/reserve")
                    .headers(h -> h.setBearerAuth(TestJwt.valid(role)))
                    .exchange()
                    .expectStatus().isForbidden();
        }
    }

    // ---------- public routes ----------

    @Test
    void login_passesSecurity_withoutToken() {
        // With no Eureka the route itself fails (503 or similar): fine, we only check security let it through.
        client.post().uri("/api/auth/login").exchange()
                .expectStatus().value(status -> {
                    assertNotEquals(401, status.intValue());
                    assertNotEquals(403, status.intValue());
                });
    }

    @Test
    void health_isPublic() {
        client.get().uri("/actuator/health").exchange()
                .expectStatus().value(status -> {
                    assertNotEquals(401, status.intValue());
                    assertNotEquals(403, status.intValue());
                });
    }

    // ---------- CORS ----------

    @Test
    void preflight_fromAllowedOrigin_isAccepted() {
        client.options().uri("/api/appointments/me")
                .header("Origin", ALLOWED_ORIGIN)
                .header("Access-Control-Request-Method", "GET")
                .header("Access-Control-Request-Headers", "authorization")
                .exchange()
                .expectHeader().valueEquals("Access-Control-Allow-Origin", ALLOWED_ORIGIN);
    }

    @Test
    void preflight_fromUnknownOrigin_getsNoCorsHeaders() {
        client.options().uri("/api/appointments/me")
                .header("Origin", "http://evil.example")
                .header("Access-Control-Request-Method", "GET")
                .exchange()
                .expectHeader().doesNotExist("Access-Control-Allow-Origin");
    }
}