package tn.issat.medical.notification_service.mail;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tn.issat.medical.notification_service.event.AppointmentEvent;

import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class EmailComposerTest {

    private static final ZoneId TUNIS = ZoneId.of("Africa/Tunis");
    private EmailComposer composer;

    @BeforeEach
    void setUp() {
        composer = new EmailComposer(TUNIS);
    }

    @Test
    void compose_createdEvent_includesAllDetailsAndPreservesAccents() {
        UUID appointmentId = UUID.randomUUID();
        AppointmentEvent event = new AppointmentEvent(
                1,
                UUID.randomUUID(),
                AppointmentEvent.TYPE_CREATED,
                appointmentId,
                UUID.randomUUID(),
                "Élodie Ben Ali",
                "elodie@mail.tn",
                UUID.randomUUID(),
                "Dr House",
                "2026-12-10",
                "09:00",
                "09:30",
                null
        );

        EmailMessage message = composer.compose(event);

        assertEquals("elodie@mail.tn", message.to());
        assertFalse(message.subject().contains("\r"));
        assertFalse(message.subject().contains("\n"));
        assertTrue(message.body().contains("Élodie Ben Ali"));
        assertTrue(message.body().contains("Dr House"));
        assertTrue(message.body().contains("2026-12-10"));
        assertTrue(message.body().contains("09:00"));
        assertTrue(message.body().contains("09:30"));
        assertTrue(message.body().contains(appointmentId.toString()));
    }

    @Test
    void compose_cancelledEvent_convertsCancelledAtToClinicLocalTime() {
        UUID appointmentId = UUID.randomUUID();
        AppointmentEvent event = new AppointmentEvent(
                1,
                UUID.randomUUID(),
                AppointmentEvent.TYPE_CANCELLED,
                appointmentId,
                UUID.randomUUID(),
                "Jane\r\nEvilHeader: injected",
                "jane@mail.tn",
                UUID.randomUUID(),
                "Dr House",
                "2026-12-10",
                "09:00",
                "09:30",
                Instant.parse("2026-12-10T08:00:00Z") // 09:00 in Africa/Tunis
        );

        EmailMessage message = composer.compose(event);

        assertEquals("jane@mail.tn", message.to());
        assertFalse(message.subject().contains("\r"));
        assertFalse(message.subject().contains("\n"));
        assertTrue(message.body().contains(appointmentId.toString()));
        assertTrue(message.body().contains("Dr House"));
        assertTrue(message.body().contains("2026-12-10"));
        assertTrue(message.body().contains("09:00"));
    }
}
