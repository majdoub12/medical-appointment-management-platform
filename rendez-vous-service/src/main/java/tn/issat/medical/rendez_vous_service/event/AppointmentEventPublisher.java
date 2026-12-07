package tn.issat.medical.rendez_vous_service.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import tn.issat.medical.rendez_vous_service.config.RabbitConfig;
import tn.issat.medical.rendez_vous_service.model.Appointment;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

@Component
public class AppointmentEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(AppointmentEventPublisher.class);
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");

    private final RabbitTemplate rabbitTemplate;
    private final ZoneId clinicZone;

    public AppointmentEventPublisher(RabbitTemplate rabbitTemplate, ZoneId clinicZone) {
        this.rabbitTemplate = rabbitTemplate;
        this.clinicZone = clinicZone;
    }

    public void publishCreated(Appointment appointment) {
        AppointmentEvent event = buildEvent(appointment, AppointmentEvent.TYPE_CREATED);
        sendSafely(RabbitConfig.ROUTING_KEY_CREATED, event);
    }

    public void publishCancelled(Appointment appointment) {
        AppointmentEvent event = buildEvent(appointment, AppointmentEvent.TYPE_CANCELLED);
        sendSafely(RabbitConfig.ROUTING_KEY_CANCELLED, event);
    }

    private AppointmentEvent buildEvent(Appointment appointment, String eventType) {
        ZonedDateTime localStart = appointment.getStartTime().atZone(clinicZone);
        ZonedDateTime localEnd = appointment.getEndTime().atZone(clinicZone);

        return new AppointmentEvent(
                AppointmentEvent.CURRENT_SCHEMA_VERSION,
                UUID.randomUUID(),
                eventType,
                appointment.getId(),
                appointment.getPatientId(),
                appointment.getPatientName(),
                appointment.getPatientEmail(),
                appointment.getDoctorId(),
                appointment.getDoctorName(),
                localStart.toLocalDate().toString(),
                localStart.format(TIME_FORMATTER),
                localEnd.format(TIME_FORMATTER),
                appointment.getCancelledAt()
        );
    }

    private void sendSafely(String routingKey, AppointmentEvent event) {
        try {
            rabbitTemplate.convertAndSend(RabbitConfig.EXCHANGE_NAME, routingKey, event);
        } catch (Exception ex) {
            // Never log patient email or name (or the raw event object)
            log.error(
                    "Failed to publish event to RabbitMQ: eventType={}, appointmentId={}",
                    event.eventType(),
                    event.appointmentId(),
                    ex
            );
        }
    }
}
