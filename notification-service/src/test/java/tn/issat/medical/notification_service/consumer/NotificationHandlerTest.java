package tn.issat.medical.notification_service.consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import tn.issat.medical.notification_service.exception.InvalidEventException;
import tn.issat.medical.notification_service.mail.EmailComposer;
import tn.issat.medical.notification_service.mail.EmailMessage;
import tn.issat.medical.notification_service.mail.ReactiveMailSender;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationHandlerTest {

    @Mock
    private ReactiveMailSender mailSender;

    private ProcessedEvents processedEvents;
    private NotificationHandler handler;

    @BeforeEach
    void setUp() {
        processedEvents = new ProcessedEvents();
        EmailComposer composer = new EmailComposer(ZoneId.of("Africa/Tunis"));
        handler = new NotificationHandler(
                JsonMapper.builder().build(),
                composer,
                mailSender,
                processedEvents,
                3L,
                1L
        );
    }

    private byte[] validEventJson(UUID eventId) {
        String json = """
                {
                  "schemaVersion": 1,
                  "eventId": "%s",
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
                """.formatted(eventId);
        return json.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void handle_transientFailureTwiceThenSuccess_retriesThreeTimesAndMarksProcessed() {
        UUID eventId = UUID.randomUUID();
        AtomicInteger attempts = new AtomicInteger(0);

        when(mailSender.send(any(EmailMessage.class))).thenReturn(Mono.defer(() -> {
            if (attempts.incrementAndGet() <= 2) {
                return Mono.error(new MailSendException("Temporary SMTP error"));
            }
            return Mono.empty();
        }));

        StepVerifier.create(handler.handle(validEventJson(eventId)))
                .verifyComplete();

        assertEquals(3, attempts.get());
        assertTrue(processedEvents.isProcessed(eventId));
    }

    @Test
    void handle_transientFailureExhaustsRetries_throwsRetryExhaustedAfterFourCallsAndDoesNotMarkProcessed() {
        UUID eventId = UUID.randomUUID();
        AtomicInteger attempts = new AtomicInteger(0);

        when(mailSender.send(any(EmailMessage.class))).thenReturn(Mono.defer(() -> {
            attempts.incrementAndGet();
            return Mono.error(new MailSendException("SMTP down"));
        }));

        StepVerifier.create(handler.handle(validEventJson(eventId)))
                .expectErrorMatches(ex -> ex.getClass().getSimpleName().contains("RetryExhausted"))
                .verify();

        assertEquals(4, attempts.get());
        assertFalse(processedEvents.isProcessed(eventId));
    }

    @Test
    void handle_nonTransientSendFailure_doesNotRetry() {
        UUID eventId = UUID.randomUUID();
        AtomicInteger attempts = new AtomicInteger(0);

        when(mailSender.send(any(EmailMessage.class))).thenReturn(Mono.defer(() -> {
            attempts.incrementAndGet();
            return Mono.error(new IllegalStateException("Invalid recipient address"));
        }));

        StepVerifier.create(handler.handle(validEventJson(eventId)))
                .expectError(IllegalStateException.class)
                .verify();

        assertEquals(1, attempts.get());
        assertFalse(processedEvents.isProcessed(eventId));
    }

    @Test
    void handle_invalidEvent_throwsInvalidEventExceptionWithoutCallingMailSender() {
        StepVerifier.create(handler.handle("not json".getBytes(StandardCharsets.UTF_8)))
                .expectError(InvalidEventException.class)
                .verify();

        verify(mailSender, never()).send(any());
    }

    @Test
    void handle_duplicateEventIdAfterSuccess_skipsSecondSend() {
        UUID eventId = UUID.randomUUID();
        when(mailSender.send(any(EmailMessage.class))).thenReturn(Mono.empty());

        StepVerifier.create(handler.handle(validEventJson(eventId)))
                .verifyComplete();
        StepVerifier.create(handler.handle(validEventJson(eventId)))
                .verifyComplete();

        verify(mailSender, times(1)).send(any(EmailMessage.class));
    }

    @Test
    void handle_failedEventArrivesAgain_retriesDeliveryBecauseNotMarkedProcessed() {
        UUID eventId = UUID.randomUUID();
        byte[] payload = validEventJson(eventId);

        when(mailSender.send(any(EmailMessage.class)))
                .thenReturn(Mono.error(new IllegalStateException("Permanent send error")))
                .thenReturn(Mono.empty());

        StepVerifier.create(handler.handle(payload))
                .expectError(IllegalStateException.class)
                .verify();
        assertFalse(processedEvents.isProcessed(eventId));

        StepVerifier.create(handler.handle(payload))
                .verifyComplete();
        assertTrue(processedEvents.isProcessed(eventId));
        verify(mailSender, times(2)).send(any(EmailMessage.class));
    }
}
