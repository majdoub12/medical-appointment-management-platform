package tn.issat.medical.rendez_vous_service.integration;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import tn.issat.medical.rendez_vous_service.model.Appointment;
import tn.issat.medical.rendez_vous_service.model.AppointmentStatus;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class BookingFlowIntegrationTest extends AbstractIntegrationTest {

    private static final UUID AVAILABLE_SLOT_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID CONTRACT_DOCTOR_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final UUID BOOKED_SLOT_ID = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
    private static final UUID UNKNOWN_SLOT_ID = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");

    @Test
    void patientBooksAvailableSlot_persistsConfirmedAndPublishesCreatedEvent() throws Exception {
        UUID patientId = UUID.randomUUID();
        String body = """
                { "slotId": "%s" }
                """.formatted(AVAILABLE_SLOT_ID);

        MvcResult result = mockMvc.perform(post("/appointments")
                        .with(patientJwt(patientId, "alice@mail.tn", "Alice Ben Ali"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.slotId").value(AVAILABLE_SLOT_ID.toString()))
                .andExpect(jsonPath("$.doctorId").value(CONTRACT_DOCTOR_ID.toString()))
                .andExpect(jsonPath("$.doctorName").value("Dr Test"))
                .andExpect(jsonPath("$.patientId").value(patientId.toString()))
                .andReturn();

        JsonNode responseJson = jsonMapper.readTree(result.getResponse().getContentAsString());
        UUID appointmentId = UUID.fromString(responseJson.get("id").asText());

        // Verify PostgreSQL state
        List<Appointment> all = appointmentRepository.findAll();
        assertEquals(1, all.size());
        Appointment saved = all.getFirst();
        assertEquals(appointmentId, saved.getId());
        assertEquals(patientId, saved.getPatientId());
        assertEquals("alice@mail.tn", saved.getPatientEmail());
        assertEquals("Alice Ben Ali", saved.getPatientName());
        assertEquals(AppointmentStatus.CONFIRMED, saved.getStatus());

        // Verify RabbitMQ event
        JsonNode event = receiveEventJson(3000);
        assertNotNull(event, "Expected APPOINTMENT_CREATED event on test.events queue");
        assertEquals("APPOINTMENT_CREATED", event.get("eventType").asText());
        assertEquals(appointmentId.toString(), event.get("appointmentId").asText());
        assertEquals("alice@mail.tn", event.get("patientEmail").asText());
        assertEquals("2026-12-20", event.get("appointmentDate").asText());
        assertEquals("09:00", event.get("startTime").asText());
        assertEquals("09:30", event.get("endTime").asText());
    }

    @Test
    void secondPatientBooksSameSlot_rejectedByPartialUniqueIndexWith409AndNoSecondEvent() throws Exception {
        UUID patient1 = UUID.randomUUID();
        UUID patient2 = UUID.randomUUID();
        String body = """
                { "slotId": "%s" }
                """.formatted(AVAILABLE_SLOT_ID);

        // First booking succeeds
        mockMvc.perform(post("/appointments")
                        .with(patientJwt(patient1, "p1@mail.tn", "Patient One"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());

        // Drain first event
        assertNotNull(receiveEventJson(3000));

        // Second booking hits stub (which returns 200) -> DB partial unique index catches duplicate -> 409
        mockMvc.perform(post("/appointments")
                        .with(patientJwt(patient2, "p2@mail.tn", "Patient Two"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict());

        assertEquals(1, appointmentRepository.count());
        assertNull(receiveEventJson(500), "No event must be published when booking fails with 409");
    }

    @Test
    void bookBookedSlot_returns409WithNoRowAndNoEvent() throws Exception {
        String body = """
                { "slotId": "%s" }
                """.formatted(BOOKED_SLOT_ID);

        mockMvc.perform(post("/appointments")
                        .with(patientJwt(UUID.randomUUID(), "p@mail.tn", "Pat"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict());

        assertEquals(0, appointmentRepository.count());
        assertNull(receiveEventJson(500));
    }

    @Test
    void bookUnknownSlot_returns404WithNoRowAndNoEvent() throws Exception {
        String body = """
                { "slotId": "%s" }
                """.formatted(UNKNOWN_SLOT_ID);

        mockMvc.perform(post("/appointments")
                        .with(patientJwt(UUID.randomUUID(), "p@mail.tn", "Pat"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNotFound());

        assertEquals(0, appointmentRepository.count());
        assertNull(receiveEventJson(500));
    }

    @Test
    void securityAndValidationChecks_enforceRolesAndInputConstraints() throws Exception {
        String validBody = """
                { "slotId": "%s" }
                """.formatted(AVAILABLE_SLOT_ID);

        // Doctor role cannot book -> 403
        mockMvc.perform(post("/appointments")
                        .with(doctorJwt(CONTRACT_DOCTOR_ID, "doc@mail.tn", "Dr Test"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody))
                .andExpect(status().isForbidden());

        // Unauthenticated -> 401
        mockMvc.perform(post("/appointments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody))
                .andExpect(status().isUnauthorized());

        // Missing slotId -> 400
        mockMvc.perform(post("/appointments")
                        .with(patientJwt(UUID.randomUUID(), "p@mail.tn", "Pat"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        // Invalid UUID -> 400
        mockMvc.perform(post("/appointments")
                        .with(patientJwt(UUID.randomUUID(), "p@mail.tn", "Pat"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"slotId\": \"not-a-uuid\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void ownershipAndHistoryEndpoints_enforceAccessControlAndExcludeEmail() throws Exception {
        UUID ownerPatientId = UUID.randomUUID();
        UUID otherPatientId = UUID.randomUUID();
        UUID otherDoctorId = UUID.randomUUID();

        String body = """
                { "slotId": "%s" }
                """.formatted(AVAILABLE_SLOT_ID);

        MvcResult created = mockMvc.perform(post("/appointments")
                        .with(patientJwt(ownerPatientId, "secret.owner@mail.tn", "Owner Patient"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();

        String appointmentId = jsonMapper.readTree(created.getResponse().getContentAsString())
                .get("id").asText();

        // Owner patient can read -> 200 (and no email in JSON)
        mockMvc.perform(get("/appointments/{id}", appointmentId)
                        .with(patientJwt(ownerPatientId, "secret.owner@mail.tn", "Owner Patient")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.patientName").value("Owner Patient"))
                .andExpect(content().string(not(containsString("secret.owner@mail.tn"))));

        // Assigned doctor can read -> 200
        mockMvc.perform(get("/appointments/{id}", appointmentId)
                        .with(doctorJwt(CONTRACT_DOCTOR_ID, "doc@mail.tn", "Dr Test")))
                .andExpect(status().isOk());

        // Other patient gets 404
        mockMvc.perform(get("/appointments/{id}", appointmentId)
                        .with(patientJwt(otherPatientId, "other@mail.tn", "Other Patient")))
                .andExpect(status().isNotFound());

        // Other doctor gets 404
        mockMvc.perform(get("/appointments/{id}", appointmentId)
                        .with(doctorJwt(otherDoctorId, "doc2@mail.tn", "Dr Other")))
                .andExpect(status().isNotFound());

        // /appointments/me lists it for owner patient
        mockMvc.perform(get("/appointments/me")
                        .with(patientJwt(ownerPatientId, "secret.owner@mail.tn", "Owner Patient")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(appointmentId))
                .andExpect(content().string(not(containsString("secret.owner@mail.tn"))));
        // Owner patient can read -> 200 (and no email in JSON)
        mockMvc.perform(get("/appointments/{id}", appointmentId)
                        .with(patientJwt(ownerPatientId, "secret.owner@mail.tn", "Owner Patient")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.patientName").value("Owner Patient"))
                .andExpect(content().string(not(containsString("secret.owner@mail.tn"))));

        // Assigned doctor can read -> 200
        mockMvc.perform(get("/appointments/{id}", appointmentId)
                        .with(doctorJwt(CONTRACT_DOCTOR_ID, "doc@mail.tn", "Dr Test")))
                .andExpect(status().isOk());

        // Other patient gets 404
        mockMvc.perform(get("/appointments/{id}", appointmentId)
                        .with(patientJwt(otherPatientId, "other@mail.tn", "Other Patient")))
                .andExpect(status().isNotFound());

        // Other doctor gets 404
        mockMvc.perform(get("/appointments/{id}", appointmentId)
                        .with(doctorJwt(otherDoctorId, "doc2@mail.tn", "Dr Other")))
                .andExpect(status().isNotFound());

        // /appointments/me lists it for owner patient
        mockMvc.perform(get("/appointments/me")
                        .with(patientJwt(ownerPatientId, "secret.owner@mail.tn", "Owner Patient")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(appointmentId))
                .andExpect(content().string(not(containsString("secret.owner@mail.tn"))));

        // /appointments/doctor/me lists it for assigned doctor
        mockMvc.perform(get("/appointments/doctor/me")
                        .with(doctorJwt(CONTRACT_DOCTOR_ID, "doc@mail.tn", "Dr Test")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].patientName").value("Owner Patient"))
                .andExpect(content().string(not(containsString("secret.owner@mail.tn"))));
    }

    @Test
    void cancelAndRebookFlow_updatesDbPublishesCancelledEventAndAllowsNextPatient() throws Exception {
        UUID patient1 = UUID.randomUUID();
        UUID patient2 = UUID.randomUUID();
        String bookBody = """
                { "slotId": "%s" }
                """.formatted(AVAILABLE_SLOT_ID);

        // 1. Patient 1 books
        MvcResult booked = mockMvc.perform(post("/appointments")
                        .with(patientJwt(patient1, "p1@mail.tn", "Patient One"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookBody))
                .andExpect(status().isCreated())
                .andReturn();

        String appointmentId = jsonMapper.readTree(booked.getResponse().getContentAsString())
                .get("id").asText();
        assertNotNull(receiveEventJson(3000)); // Drain APPOINTMENT_CREATED

        // 2. Non-owner cancel -> 404, no event
        mockMvc.perform(patch("/appointments/{id}/cancel", appointmentId)
                        .with(patientJwt(patient2, "p2@mail.tn", "Patient Two")))
                .andExpect(status().isNotFound());
        assertNull(receiveEventJson(500));

        // 3. Owner cancels -> 200, CANCELLED with cancelledAt, APPOINTMENT_CANCELLED event emitted
        mockMvc.perform(patch("/appointments/{id}/cancel", appointmentId)
                        .with(patientJwt(patient1, "p1@mail.tn", "Patient One")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledAt").isNotEmpty());

        Appointment cancelledEntity = appointmentRepository.findById(UUID.fromString(appointmentId)).orElseThrow();
        assertEquals(AppointmentStatus.CANCELLED, cancelledEntity.getStatus());
        assertNotNull(cancelledEntity.getCancelledAt());

        JsonNode cancelEvent = receiveEventJson(3000);
        assertNotNull(cancelEvent, "Expected APPOINTMENT_CANCELLED event");
        assertEquals("APPOINTMENT_CANCELLED", cancelEvent.get("eventType").asText());
        assertEquals(appointmentId, cancelEvent.get("appointmentId").asText());
        assertFalse(cancelEvent.get("cancelledAt").isNull());

        // 4. Cancelling again -> 409, no extra event
        mockMvc.perform(patch("/appointments/{id}/cancel", appointmentId)
                        .with(patientJwt(patient1, "p1@mail.tn", "Patient One")))
                .andExpect(status().isConflict());
        assertNull(receiveEventJson(500));

        // 5. Patient 2 rebooks the same slot -> 201 (partial unique index allows 1 CANCELLED + 1 CONFIRMED)
        mockMvc.perform(post("/appointments")
                        .with(patientJwt(patient2, "p2@mail.tn", "Patient Two"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        assertEquals(2, appointmentRepository.count());
    }
}

