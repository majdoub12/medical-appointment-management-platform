package tn.issat.medical.rendez_vous_service.integration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tn.issat.medical.rendez_vous_service.support.TestJwt;
import tools.jackson.databind.JsonNode;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

class JwtSecurityIntegrationTest extends AbstractIntegrationTest {

    private static final String MY_APPOINTMENTS = "/appointments/me";
    private static final String DOCTOR_APPOINTMENTS = "/appointments/doctor/me";

    private MockHttpServletResponse call(String path, String token) throws Exception {
        MockHttpServletRequestBuilder request = get(path);
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return mockMvc.perform(request).andReturn().getResponse();
    }

    private static void assertCleanUnauthorized(MockHttpServletResponse response, String label) throws Exception {
        assertEquals(401, response.getStatus(), label);
        String challenge = response.getHeader("WWW-Authenticate");
        assertNotNull(challenge, label + ": missing WWW-Authenticate header");
        assertTrue(challenge.startsWith("Bearer"), label + ": " + challenge);
        String body = response.getContentAsString();
        assertFalse(body.contains("Exception"), label + ": body leaks an exception name");
        assertFalse(body.contains("at tn."), label + ": body leaks a stack trace");
    }

    // ---------- authentication: what must be refused with 401 ----------

    static Stream<Arguments> tokensThatMustBeRejected() {
        return TestJwt.invalidTokens("PATIENT").entrySet().stream()
                .map(entry -> Arguments.of(entry.getKey(), entry.getValue()));
    }

    @ParameterizedTest(name = "{0} token -> 401")
    @MethodSource("tokensThatMustBeRejected")
    void invalidTokens_areRejectedWith401(String label, String token) throws Exception {
        assertCleanUnauthorized(call(MY_APPOINTMENTS, token), label);
    }

    @Test
    void missingToken_isRejectedWith401() throws Exception {
        assertCleanUnauthorized(call(MY_APPOINTMENTS, null), "no token");
    }

    // ---------- authorization: valid signature, wrong or missing role -> 403 ----------

    static Stream<Arguments> validTokensWithWrongRole() {
        return Stream.of(
                Arguments.of("MEDECIN on a patient route", TestJwt.valid("MEDECIN")),
                Arguments.of("no role claim", TestJwt.withoutRole()),
                Arguments.of("role ADMIN", TestJwt.valid("ADMIN")),
                Arguments.of("lowercase role", TestJwt.valid("patient"))
        );
    }

    @ParameterizedTest(name = "{0} -> 403")
    @MethodSource("validTokensWithWrongRole")
    void validSignatureButWrongRole_isForbidden(String label, String token) throws Exception {
        assertEquals(403, call(MY_APPOINTMENTS, token).getStatus(), label);
    }

    @Test
    void patientToken_canReadOwnHistory() throws Exception {
        MockHttpServletResponse response = call(MY_APPOINTMENTS, TestJwt.valid("PATIENT"));
        assertEquals(200, response.getStatus());
        JsonNode body = jsonMapper.readTree(response.getContentAsString());
        assertTrue(body.isArray());
        assertEquals(0, body.size());
    }

    @Test
    void roleSeparation_isSymmetric() throws Exception {
        assertEquals(200, call(DOCTOR_APPOINTMENTS, TestJwt.valid("MEDECIN")).getStatus());
        assertEquals(403, call(DOCTOR_APPOINTMENTS, TestJwt.valid("PATIENT")).getStatus());
    }

    // ---------- actuator exposure ----------

    @Test
    void healthEndpoint_isPublic() throws Exception {
        int status = call("/actuator/health", null).getStatus();
        assertNotEquals(401, status);
        assertNotEquals(403, status);
    }

    @Test
    void envEndpoint_isNeverServed() throws Exception {
        assertNotEquals(200, call("/actuator/env", null).getStatus());
        assertNotEquals(200, call("/actuator/env", TestJwt.valid("PATIENT")).getStatus());
        assertNotEquals(200, call("/actuator/env", TestJwt.valid("MEDECIN")).getStatus());
    }
}