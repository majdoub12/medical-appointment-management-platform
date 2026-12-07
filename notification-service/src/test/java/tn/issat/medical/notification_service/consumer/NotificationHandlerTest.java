package tn.issat.medical.notification_service.consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import tn.issat.medical.notification_service.mail.EmailComposer;
import tn.issat.medical.notification_service.mail.EmailMessage;
import tn.issat.medical.notification_service.mail.ReactiveMailSender;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.ZoneId;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationHandlerTest {

    @Mock
    private ReactiveMailSender mailSender;

    private NotificationHandler handler;

    @BeforeEach
    void setUp() {
        EmailComposer composer = new EmailComposer(ZoneId.of("Africa/Tunis"));
        handler = new NotificationHandler(JsonMapper.builder().build(), composer, mailSender);
    }

    @Test
    void handle_validCreatedEvent_sendsEmailAndCompletes() {
        when(mailSender.send(any(EmailMessage.class))).thenReturn(Mono.empty());

        String json = """
                {
                  "schemaVersion": 1,
                  "eventId": "11111111-1111-1111-1111-111111111111",
                  "eventType": "APPOINTMENT_CREATED",
                  "appointmentId": "22222222-2222-2222-2222-222222222222",
                  "patientId": "33333333-3333-3333-3333-333333333333",
                  "patientName": "Élodie",
                  "patientEmail": "elodie@mail.com",
                  "doctorId": "44444444-4444-4444-4444-444444444444",
                  "doctorName": "Dr House",
                  "appointmentDate": "2026-12-10",
                  "startTime": "09:00",
                  "endTime": "09:30",
                  "cancelledAt": null
                }
                """;

        StepVerifier.create(handler.handle(json.getBytes(StandardCharsets.UTF_8)))
                .verifyComplete();

        verify(mailSender, times(1)).send(any(EmailMessage.class));
    }

    @Test
    void handle_validCancelledEvent_sendsEmailAndCompletes() {
        when(mailSender.send(any(EmailMessage.class))).thenReturn(Mono.empty());

        String json = """
                {
                  "schemaVersion": 1,
                  "eventId": "11111111-1111-1111-1111-111111111111",
                  "eventType": "APPOINTMENT_CANCELLED",
                  "appointmentId": "22222222-2222-2222-2222-222222222222",
                  "patientId": "33333333-3333-3333-3333-333333333333",
                  "patientName": "Jane Doe",
                  "patientEmail": "jane@mail.com",
                  "doctorId": "44444444-4444-4444-4444-444444444444",
                  "doctorName": "Dr House",
                  "appointmentDate": "2026-12-10",
                  "startTime": "09:00",
                  "endTime": "09:30",
                  "cancelledAt": "2026-12-07T08:30:00Z"
                }
                """;

        StepVerifier.create(handler.handle(json.getBytes(StandardCharsets.UTF_8)))
                .verifyComplete();

        verify(mailSender, times(1)).send(any(EmailMessage.class));
    }

    @Test
    void handle_extraUnknownField_sendsEmailAndCompletes() {
        when(mailSender.send(any(EmailMessage.class))).thenReturn(Mono.empty());

        String json = """
                {
                  "schemaVersion": 2,
                  "eventId": "11111111-1111-1111-1111-111111111111",
                  "eventType": "APPOINTMENT_CREATED",
                  "appointmentId": "22222222-2222-2222-2222-222222222222",
                  "patientEmail": "jane@mail.com",
                  "futureExtraField": "some-new-metadata"
                }
                """;

        StepVerifier.create(handler.handle(json.getBytes(StandardCharsets.UTF_8)))
                .verifyComplete();

        verify(mailSender, times(1)).send(any(EmailMessage.class));
    }

    @Test
    void handle_malformedJson_emitsErrorWithoutCallingMailSender() {
        StepVerifier.create(handler.handle("not json".getBytes(StandardCharsets.UTF_8)))
                .expectError()
                .verify();

        verify(mailSender, never()).send(any());
    }

    @Test
    void handle_missingPatientEmail_emitsErrorWithoutCallingMailSender() {
        String json = """
                {
                  "eventId": "11111111-1111-1111-1111-111111111111",
                  "eventType": "APPOINTMENT_CREATED",
                  "appointmentId": "22222222-2222-2222-2222-222222222222"
                }
                """;

        StepVerifier.create(handler.handle(json.getBytes(StandardCharsets.UTF_8)))
                .expectError(IllegalArgumentException.class)
                .verify();

        verify(mailSender, never()).send(any());
    }

    @Test
    void handle_unknownEventType_emitsErrorWithoutCallingMailSender() {
        String json = """
                {
                  "eventId": "11111111-1111-1111-1111-111111111111",
                  "eventType": "APPOINTMENT_RESCHEDULED",
                  "appointmentId": "22222222-2222-2222-2222-222222222222",
                  "patientEmail": "jane@mail.com"
                }
                """;

        StepVerifier.create(handler.handle(json.getBytes(StandardCharsets.UTF_8)))
                .expectError(IllegalArgumentException.class)
                .verify();

        verify(mailSender, never()).send(any());
    }
}
