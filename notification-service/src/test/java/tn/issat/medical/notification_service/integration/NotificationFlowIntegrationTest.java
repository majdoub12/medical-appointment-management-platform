package tn.issat.medical.notification_service.integration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.JsonNode;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(OutputCaptureExtension.class)
class NotificationFlowIntegrationTest extends AbstractNotificationIntegrationTest {

    @Test
    void validCreatedEvent_deliversConfirmationEmailAndLogsNoPii(CapturedOutput output) throws Exception {
        UUID appointmentId = UUID.randomUUID();
        String patientName = "Élodie Mansour";
        String patientEmail = "patient-" + UUID.randomUUID() + "@example.test";

        publish("appointment.created", eventJson(
                UUID.randomUUID(), "APPOINTMENT_CREATED", appointmentId,
                patientName, patientEmail, "Dr House",
                "2026-12-20", "09:00", "09:30", null));

        JsonNode mail = awaitMailTo(patientEmail);
        String textBody = mailpitMessageText(mail.get("ID").asText());

        assertTrue(textBody.contains(patientName), textBody);
        assertTrue(textBody.contains("Dr House"), textBody);
        assertTrue(textBody.contains("2026-12-20"), textBody);
        assertTrue(textBody.contains("09:00"), textBody);
        assertTrue(textBody.contains("09:30"), textBody);
        assertTrue(textBody.contains(appointmentId.toString()), textBody);
        assertEquals(1, mailsTo(patientEmail).size());

        String logs = output.getAll();
        assertFalse(logs.contains(patientEmail), "Logs must never contain patientEmail");
        assertFalse(logs.contains(patientName), "Logs must never contain patientName");
    }

    @Test
    void validCancelledEvent_convertsCancelledAtToClinicZone() throws Exception {
        UUID appointmentId = UUID.randomUUID();
        String patientEmail = "patient-" + UUID.randomUUID() + "@example.test";

        publish("appointment.cancelled", eventJson(
                UUID.randomUUID(), "APPOINTMENT_CANCELLED", appointmentId,
                "Sami Trabelsi", patientEmail, "Dr Cuddy",
                "2026-12-20", "14:00", "14:30",
                "2026-12-10T08:00:00Z")); // 09:00 in Africa/Tunis (+01:00)

        JsonNode mail = awaitMailTo(patientEmail);
        String textBody = mailpitMessageText(mail.get("ID").asText());

        assertTrue(textBody.contains(appointmentId.toString()), textBody);
        assertTrue(textBody.contains("Dr Cuddy"), textBody);
        assertTrue(textBody.contains("2026-12-10"), textBody);
        assertTrue(textBody.contains("09:00"), "Expected 09:00 clinic time in body, got:\n" + textBody);
    }

    @Test
    void duplicateEventId_isIgnored_whileOtherEventsStillArrive() throws Exception {
        UUID duplicateEventId = UUID.randomUUID();
        String email1 = "patient-" + UUID.randomUUID() + "@example.test";
        String email2 = "sentinel-" + UUID.randomUUID() + "@example.test";

        String duplicatePayload = eventJson(
                duplicateEventId, "APPOINTMENT_CREATED", UUID.randomUUID(),
                "Dup Patient", email1, "Dr Wilson",
                "2026-12-21", "10:00", "10:30", null);
        String sentinelPayload = eventJson(
                UUID.randomUUID(), "APPOINTMENT_CREATED", UUID.randomUUID(),
                "Sentinel Patient", email2, "Dr Wilson",
                "2026-12-21", "11:00", "11:30", null);

        publish("appointment.created", duplicatePayload);
        publish("appointment.created", duplicatePayload);
        publish("appointment.created", sentinelPayload);

        // Messages are consumed one at a time, in order. When the sentinel's email has arrived,
        // the duplicate has already been handled (and skipped).
        awaitMailTo(email2);

        assertEquals(1, mailsTo(email1).size(), "The duplicate eventId must produce only one email");
        assertEquals(1, mailsTo(email2).size());
    }

    @Test
    void poisonMessages_routeToDlqWithNoEmailsAndNoPiiLogged(CapturedOutput output) throws Exception {
        UUID marker = UUID.randomUUID();
        String leakedEmail = "poison-" + UUID.randomUUID() + "@example.test";
        String leakedName = "PoisonSecretName";

        // 1. Malformed JSON (the marker lets us recognise it in the DLQ)
        publish("appointment.created", "not json " + marker);

        // 2. Valid JSON, missing patientEmail
        publish("appointment.created", """
                {
                  "eventId": "%s",
                  "eventType": "APPOINTMENT_CREATED",
                  "appointmentId": "%s",
                  "patientName": "%s"
                }
                """.formatted(marker, UUID.randomUUID(), leakedName));

        // 3. Unknown eventType
        publish("appointment.unknown", eventJson(
                marker, "APPOINTMENT_UNKNOWN", UUID.randomUUID(),
                leakedName, leakedEmail, "Dr House",
                "2026-12-22", "09:00", "09:30", null));

        awaitDlqMessagesContaining(marker.toString(), 3);

        assertTrue(mailsTo(leakedEmail).isEmpty(), "No email may be sent for a rejected event");

        String logs = output.getAll();
        assertFalse(logs.contains(leakedEmail), "Logs must never leak email on poison messages");
        assertFalse(logs.contains(leakedName), "Logs must never leak name on poison messages");
    }
}