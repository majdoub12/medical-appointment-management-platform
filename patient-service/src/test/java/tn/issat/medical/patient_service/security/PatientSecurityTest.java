package tn.issat.medical.patient_service.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tn.issat.medical.patient_service.config.SecurityConfig;
import tn.issat.medical.patient_service.controller.PatientController;
import tn.issat.medical.patient_service.service.PatientService;
import tn.issat.medical.patient_service.support.TestJwt;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

@WebMvcTest(PatientController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = "jwt.secret=" + TestJwt.SECRET_BASE64)
class PatientSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PatientService patientService;

    private int status(MockHttpServletRequestBuilder request, String token) throws Exception {
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return mockMvc.perform(request).andReturn().getResponse().getStatus();
    }

    private static void assertPassesSecurity(int status, String label) {
        assertNotEquals(401, status, label);
        assertNotEquals(403, status, label);
    }

    private static MockHttpServletRequestBuilder putProfile() {
        // An empty body fails validation (400): enough to prove the request got past security.
        return put("/patients/me").contentType(MediaType.APPLICATION_JSON).content("{}");
    }

    @Test
    void patient_canReachOwnProfileRoutes() throws Exception {
        String token = TestJwt.valid("PATIENT");
        assertPassesSecurity(status(get("/patients/me"), token), "GET as PATIENT");
        assertPassesSecurity(status(putProfile(), token), "PUT as PATIENT");
    }

    @Test
    void doctor_isForbiddenOnPatientRoutes() throws Exception {
        String token = TestJwt.valid("MEDECIN");
        assertEquals(403, status(get("/patients/me"), token));
        assertEquals(403, status(putProfile(), token));
    }

    @Test
    void validSignatureWithoutRole_isForbidden() throws Exception {
        assertEquals(403, status(get("/patients/me"), TestJwt.withoutRole()));
    }

    @Test
    void anonymous_isUnauthorized() throws Exception {
        assertEquals(401, status(get("/patients/me"), null));
        assertEquals(401, status(putProfile(), null));
    }

    @Test
    void brokenTokens_areUnauthorized() throws Exception {
        for (Map.Entry<String, String> token : TestJwt.invalidTokens("PATIENT").entrySet()) {
            assertEquals(401, status(get("/patients/me"), token.getValue()), token.getKey());
        }
    }
}