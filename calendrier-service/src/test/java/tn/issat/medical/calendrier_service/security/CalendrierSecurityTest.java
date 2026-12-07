package tn.issat.medical.calendrier_service.security;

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
import tn.issat.medical.calendrier_service.config.SecurityConfig;
import tn.issat.medical.calendrier_service.controller.InternalSlotController;
import tn.issat.medical.calendrier_service.controller.SlotController;
import tn.issat.medical.calendrier_service.service.SlotService;
import tn.issat.medical.calendrier_service.support.TestJwt;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@WebMvcTest({SlotController.class, InternalSlotController.class})
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "jwt.secret=" + TestJwt.SECRET_BASE64,
        "internal.api-key=test-internal-key"
})
class CalendrierSecurityTest {

    private static final String KEY_HEADER = "X-Internal-Key";
    private static final String RIGHT_KEY = "test-internal-key";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SlotService slotService;

    private int status(MockHttpServletRequestBuilder request, String token, String internalKey) throws Exception {
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        if (internalKey != null) {
            request.header(KEY_HEADER, internalKey);
        }
        return mockMvc.perform(request).andReturn().getResponse().getStatus();
    }

    private int status(MockHttpServletRequestBuilder request, String token) throws Exception {
        return status(request, token, null);
    }

    private static void assertPassesSecurity(int status, String label) {
        assertNotEquals(401, status, label);
        assertNotEquals(403, status, label);
    }

    private static MockHttpServletRequestBuilder createSlot() {
        return post("/calendars/slots").contentType(MediaType.APPLICATION_JSON).content("{}");
    }

    private static MockHttpServletRequestBuilder generateSlots() {
        return post("/calendars/slots/generate").contentType(MediaType.APPLICATION_JSON).content("{}");
    }

    private static MockHttpServletRequestBuilder deleteSlot() {
        return delete("/calendars/slots/" + UUID.randomUUID());
    }

    private static MockHttpServletRequestBuilder listSlots() {
        return get("/calendars/doctors/" + UUID.randomUUID() + "/slots");
    }

    private static MockHttpServletRequestBuilder reserve() {
        return post("/internal/slots/" + UUID.randomUUID() + "/reserve");
    }

    // ---------- role matrix on the public API ----------

    @Test
    void doctor_canManageSlots() throws Exception {
        String token = TestJwt.valid("MEDECIN");
        assertPassesSecurity(status(createSlot(), token), "create");
        assertPassesSecurity(status(generateSlots(), token), "generate");
        assertPassesSecurity(status(deleteSlot(), token), "delete");
    }

    @Test
    void patient_cannotManageSlots() throws Exception {
        String token = TestJwt.valid("PATIENT");
        assertEquals(403, status(createSlot(), token));
        assertEquals(403, status(generateSlots(), token));
        assertEquals(403, status(deleteSlot(), token));
    }

    @Test
    void anyAuthenticatedUser_canListSlots() throws Exception {
        assertPassesSecurity(status(listSlots(), TestJwt.valid("PATIENT")), "patient");
        assertPassesSecurity(status(listSlots(), TestJwt.valid("MEDECIN")), "doctor");
    }

    @Test
    void anonymous_isUnauthorizedOnThePublicApi() throws Exception {
        assertEquals(401, status(createSlot(), null));
        assertEquals(401, status(generateSlots(), null));
        assertEquals(401, status(deleteSlot(), null));
        assertEquals(401, status(listSlots(), null));
    }

    @Test
    void brokenTokens_areUnauthorized() throws Exception {
        for (Map.Entry<String, String> token : TestJwt.invalidTokens("MEDECIN").entrySet()) {
            assertEquals(401, status(createSlot(), token.getValue()), token.getKey());
        }
    }

    // ---------- internal endpoints ----------

    @Test
    void internal_withoutKeyOrToken_isUnauthorized() throws Exception {
        assertEquals(401, status(reserve(), null));
    }

    @Test
    void internal_withWrongKey_isUnauthorized() throws Exception {
        assertEquals(401, status(reserve(), null, "not-the-key"));
    }

    @Test
    void internal_withUserTokenButNoKey_isForbidden() throws Exception {
        assertEquals(403, status(reserve(), TestJwt.valid("PATIENT")));
        assertEquals(403, status(reserve(), TestJwt.valid("MEDECIN")));
    }

    @Test
    void internal_withRightKey_isAllowed() throws Exception {
        assertEquals(200, status(reserve(), null, RIGHT_KEY));
        assertEquals(200, status(post("/internal/slots/" + UUID.randomUUID() + "/release"), null, RIGHT_KEY));
    }

    /**
     * With the current filter order, the Bearer filter runs AFTER the key filter and replaces the
     * INTERNAL authentication by the user's. So a key sent together with a user token does NOT open /internal.
     * (If this ever returns 200, the filter order changed: review it.)
     */
    @Test
    void internal_keyTogetherWithUserToken_isForbidden() throws Exception {
        assertEquals(403, status(reserve(), TestJwt.valid("PATIENT"), RIGHT_KEY));
    }

    /** The internal key must open /internal/** and nothing else. */
    @Test
    void internalKey_doesNotOpenThePublicApi() throws Exception {
        assertEquals(401, status(createSlot(), null, RIGHT_KEY));
        assertEquals(401, status(listSlots(), null, RIGHT_KEY));
    }
}