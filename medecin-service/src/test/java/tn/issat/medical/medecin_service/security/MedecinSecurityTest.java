package tn.issat.medical.medecin_service.security;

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
import tn.issat.medical.medecin_service.config.SecurityConfig;
import tn.issat.medical.medecin_service.controller.MedecinController;
import tn.issat.medical.medecin_service.controller.SpecialtyController;
import tn.issat.medical.medecin_service.service.MedecinService;
import tn.issat.medical.medecin_service.support.TestJwt;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

@WebMvcTest({MedecinController.class, SpecialtyController.class})
@Import(SecurityConfig.class)
@TestPropertySource(properties = "jwt.secret=" + TestJwt.SECRET_BASE64)
class MedecinSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MedecinService medecinService;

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
        return put("/doctors/me").contentType(MediaType.APPLICATION_JSON).content("{}");
    }

    @Test
    void doctor_canManageOwnProfile() throws Exception {
        String token = TestJwt.valid("MEDECIN");
        assertPassesSecurity(status(putProfile(), token), "PUT /doctors/me as MEDECIN");
        assertPassesSecurity(status(get("/doctors/me"), token), "GET /doctors/me as MEDECIN");
    }

    /** If the /doctors/** rule were placed before /doctors/me, a patient could reach these. */
    @Test
    void patient_cannotReachDoctorProfile_ruleOrderMatters() throws Exception {
        String token = TestJwt.valid("PATIENT");
        assertEquals(403, status(putProfile(), token));
        assertEquals(403, status(get("/doctors/me"), token));
    }

    @Test
    void anyAuthenticatedUser_canBrowseDoctorsAndSpecialties() throws Exception {
        for (String role : new String[]{"PATIENT", "MEDECIN"}) {
            String token = TestJwt.valid(role);
            assertPassesSecurity(status(get("/doctors"), token), "GET /doctors as " + role);
            assertPassesSecurity(status(get("/doctors/" + UUID.randomUUID()), token), "GET /doctors/{id} as " + role);
            assertPassesSecurity(status(get("/specialties"), token), "GET /specialties as " + role);
        }
    }

    @Test
    void anonymous_isUnauthorizedEverywhere() throws Exception {
        assertEquals(401, status(get("/doctors"), null));
        assertEquals(401, status(get("/specialties"), null));
        assertEquals(401, status(putProfile(), null));
    }

    @Test
    void unknownPaths_areDeniedByDefault() throws Exception {
        assertEquals(403, status(get("/something-else"), TestJwt.valid("MEDECIN")));
    }

    @Test
    void brokenTokens_areUnauthorized() throws Exception {
        for (Map.Entry<String, String> token : TestJwt.invalidTokens("MEDECIN").entrySet()) {
            assertEquals(401, status(get("/specialties"), token.getValue()), token.getKey());
        }
    }
}