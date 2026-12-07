package tn.issat.medical.rendez_vous_service.dto;

import tn.issat.medical.rendez_vous_service.model.AppointmentStatus;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AppointmentResponse(
        UUID id,
        UUID slotId,
        UUID patientId,
        String patientName,
        UUID doctorId,
        String doctorName,
        OffsetDateTime startTime,
        OffsetDateTime endTime,
        AppointmentStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime cancelledAt
) {
}
