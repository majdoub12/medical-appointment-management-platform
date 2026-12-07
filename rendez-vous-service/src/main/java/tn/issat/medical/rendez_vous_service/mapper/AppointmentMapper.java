package tn.issat.medical.rendez_vous_service.mapper;

import tn.issat.medical.rendez_vous_service.dto.AppointmentResponse;
import tn.issat.medical.rendez_vous_service.model.Appointment;

import java.time.ZoneId;

public final class AppointmentMapper {

    private AppointmentMapper() {
    }

    public static AppointmentResponse toResponse(Appointment appointment, ZoneId clinicZone) {
        return new AppointmentResponse(
                appointment.getId(),
                appointment.getSlotId(),
                appointment.getPatientId(),
                appointment.getPatientName(),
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
