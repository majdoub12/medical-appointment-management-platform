package tn.issat.medical.rendez_vous_service.event;

import java.time.Instant;
import java.util.UUID;

public record AppointmentEvent(
        int schemaVersion,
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
    public static final int CURRENT_SCHEMA_VERSION = 1;
    public static final String TYPE_CREATED = "APPOINTMENT_CREATED";
    public static final String TYPE_CANCELLED = "APPOINTMENT_CANCELLED";
}
