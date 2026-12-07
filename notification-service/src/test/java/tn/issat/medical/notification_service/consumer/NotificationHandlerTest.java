package tn.issat.medical.notification_service.consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;

class NotificationHandlerTest {

    private NotificationHandler handler;

    @BeforeEach
    void setUp() {
        handler = new NotificationHandler(JsonMapper.builder().build());
    }

    @Test
    void handle_validCreatedEvent_completes() {
        String json = """
                {
                  "schemaVersion": 1,
                  "eventId": "11111111-1111-1111-1111-111111111111",
                  "eventType": "APPOINTMENT_CREATED",
                  "appointmentId": "22222222-2222-2222-2222-222222222222",
                  "patientId": "33333333-3333-3333-3333-333333333333",
                  "patientName": "Jane Doe",
                  "patientEmail": "jane@mail.com",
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
    }

    @Test
    void handle_validCancelledEvent_completes() {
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
    }

    @Test
    void handle_extraUnknownField_isIgnoredAndCompletes() {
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
    }

    @Test
    void handle_malformedJson_emitsError() {
        StepVerifier.create(handler.handle("not json".getBytes(StandardCharsets.UTF_8)))
                .expectError()
                .verify();
    }

    @Test
    void handle_missingPatientEmail_emitsError() {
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
    }

    @Test
    void handle_unknownEventType_emitsError() {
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
    }
}
