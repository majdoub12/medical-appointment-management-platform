package tn.issat.medical.notification_service.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AppointmentEvent(
        Integer schemaVersion,
        UUID eventId,
        String eventType,
        UUID appointmentId,
        UUID patientId,
        String patientName,
        String patientEmail,
        UUID doctorId,
        String doctorName,
        String appointmentDate,
        String startTime,
        String endTime,
        Instant cancelledAt
) {
    public static final String TYPE_CREATED = "APPOINTMENT_CREATED";
    public static final String TYPE_CANCELLED = "APPOINTMENT_CANCELLED";
}
