package tn.issat.medical.calendrier_service.dto;

import tn.issat.medical.calendrier_service.model.AvailabilitySlot;
import tn.issat.medical.calendrier_service.model.SlotStatus;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.UUID;

public record SlotResponse(
        UUID id,
        UUID doctorId,
        String doctorName,
        OffsetDateTime startTime,
        OffsetDateTime endTime,
        SlotStatus status
) {
    public static SlotResponse fromEntity(AvailabilitySlot slot, ZoneId clinicZone) {
        return new SlotResponse(
                slot.getId(),
                slot.getDoctorId(),
                slot.getDoctorName(),
                slot.getStartTime().atZone(clinicZone).toOffsetDateTime(),
                slot.getEndTime().atZone(clinicZone).toOffsetDateTime(),
                slot.getStatus()
        );
    }
}
