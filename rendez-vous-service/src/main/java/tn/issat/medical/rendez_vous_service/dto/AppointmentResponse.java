package tn.issat.medical.rendez_vous_service.dto;

import tn.issat.medical.rendez_vous_service.model.Appointment;
import tn.issat.medical.rendez_vous_service.model.AppointmentStatus;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.UUID;

public record AppointmentResponse(
        UUID id,
        UUID slotId,
        UUID patientId,
        UUID doctorId,
        String doctorName,
        OffsetDateTime startTime,
        OffsetDateTime endTime,
        AppointmentStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime cancelledAt
) {
    public static AppointmentResponse fromEntity(Appointment appointment, ZoneId clinicZone) {
        return new AppointmentResponse(
                appointment.getId(),
                appointment.getSlotId(),
                appointment.getPatientId(),
                appointment.getDoctorId(),
                appointment.getDoctorName(),
                appointment.getStartTime().atZone(clinicZone).toOffsetDateTime(),
                appointment.getEndTime().atZone(clinicZone).toOffsetDateTime(),
                appointment.getStatus(),
                appointment.getCreatedAt().atZone(clinicZone).toOffsetDateTime(),
                appointment.getCancelledAt() != null
                        ? appointment.getCancelledAt().atZone(clinicZone).toOffsetDateTime()
                        : null
        );
    }
}
