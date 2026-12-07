package tn.issat.medical.rendez_vous_service.event;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tn.issat.medical.rendez_vous_service.config.RabbitConfig;
import tn.issat.medical.rendez_vous_service.model.Appointment;
import tn.issat.medical.rendez_vous_service.model.AppointmentStatus;

import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AppointmentEventPublisherTest {

    private static final ZoneId TUNIS = ZoneId.of("Africa/Tunis");

    @Mock
    private RabbitTemplate rabbitTemplate;

    private AppointmentEventPublisher publisher;

    @BeforeEach
    void setUp() {
        publisher = new AppointmentEventPublisher(rabbitTemplate, TUNIS);
    }

    private Appointment buildAppointment(AppointmentStatus status, Instant cancelledAt) {
        Appointment a = new Appointment(
                UUID.randomUUID(),
                "jane@mail.com",
                "Jane Doe",
                UUID.randomUUID(),
                "Dr House",
                UUID.randomUUID(),
                Instant.parse("2026-12-10T08:00:00Z"), // 09:00 Africa/Tunis
                Instant.parse("2026-12-10T08:30:00Z"), // 09:30 Africa/Tunis
                status,
                Instant.parse("2026-12-07T07:00:00Z")
        );
        a.setId(UUID.randomUUID());
        a.setCancelledAt(cancelledAt);
        return a;
    }

    @Test
    void publishCreated_sendsFormattedJsonEventToCreatedRoutingKey() {
        Appointment appointment = buildAppointment(AppointmentStatus.CONFIRMED, null);

        publisher.publishCreated(appointment);

        ArgumentCaptor<AppointmentEvent> captor = ArgumentCaptor.forClass(AppointmentEvent.class);
        verify(rabbitTemplate, times(1)).convertAndSend(
                eq(RabbitConfig.EXCHANGE_NAME),
                eq(RabbitConfig.ROUTING_KEY_CREATED),
                captor.capture()
        );

        AppointmentEvent event = captor.getValue();
        assertEquals(1, event.schemaVersion());
        assertNotNull(event.eventId());
        assertEquals(AppointmentEvent.TYPE_CREATED, event.eventType());
        assertEquals(appointment.getId(), event.appointmentId());
        assertEquals("2026-12-10", event.appointmentDate());
        assertEquals("09:00", event.startTime());
        assertEquals("09:30", event.endTime());
        assertNull(event.cancelledAt());
    }

    @Test
    void publishCancelled_sendsEventWithCancelledAtToCancelledRoutingKey() {
        Instant cancelledAt = Instant.parse("2026-12-07T09:15:00Z");
        Appointment appointment = buildAppointment(AppointmentStatus.CANCELLED, cancelledAt);

        publisher.publishCancelled(appointment);

        ArgumentCaptor<AppointmentEvent> captor = ArgumentCaptor.forClass(AppointmentEvent.class);
        verify(rabbitTemplate, times(1)).convertAndSend(
                eq(RabbitConfig.EXCHANGE_NAME),
                eq(RabbitConfig.ROUTING_KEY_CANCELLED),
                captor.capture()
        );

        AppointmentEvent event = captor.getValue();
        assertEquals(AppointmentEvent.TYPE_CANCELLED, event.eventType());
        assertEquals(cancelledAt, event.cancelledAt());
    }

    @Test
    void publish_whenBrokerThrows_doesNotPropagateException() {
        Appointment appointment = buildAppointment(AppointmentStatus.CONFIRMED, null);
        doThrow(new AmqpException("Broker unavailable"))
                .when(rabbitTemplate).convertAndSend(anyString(), anyString(), any(Object.class));

        assertDoesNotThrow(() -> publisher.publishCreated(appointment));
    }
}
