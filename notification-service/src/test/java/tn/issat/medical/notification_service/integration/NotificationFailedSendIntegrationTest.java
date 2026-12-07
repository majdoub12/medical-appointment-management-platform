package tn.issat.medical.notification_service.integration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(OutputCaptureExtension.class)
class NotificationFailedSendIntegrationTest extends AbstractNotificationIntegrationTest {

    @Autowired
    private JavaMailSenderImpl javaMailSender;

    private String originalHost;
    private int originalPort;

    @BeforeEach
    void pointMailSenderAtClosedPort() {
        originalHost = javaMailSender.getHost();
        originalPort = javaMailSender.getPort();
        javaMailSender.setHost("127.0.0.1");
        javaMailSender.setPort(1);
    }

    @AfterEach
    void restoreMailSender() {
        javaMailSender.setHost(originalHost);
        javaMailSender.setPort(originalPort);
    }

    @Test
    void smtpUnavailable_exhaustsRetriesAndMovesMessageToDlqWithoutLeakingPii(CapturedOutput output) throws Exception {
        UUID eventId = UUID.randomUUID();
        String patientEmail = "fail-" + UUID.randomUUID() + "@example.test";
        String patientName = "UnreachableRecipient";

        publish("appointment.created", eventJson(
                eventId, "APPOINTMENT_CREATED", UUID.randomUUID(),
                patientName, patientEmail, "Dr House",
                "2026-12-23", "09:00", "09:30", null));

        awaitDlqMessagesContaining(eventId.toString(), 1);

        assertTrue(mailsTo(patientEmail).isEmpty(), "No email may be delivered when SMTP is down");

        String logs = output.getAll();
        assertFalse(logs.contains(patientEmail), "SMTP failure logs must never leak patientEmail");
        assertFalse(logs.contains(patientName), "SMTP failure logs must never leak patientName");
    }
}