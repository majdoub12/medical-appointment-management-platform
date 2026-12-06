package tn.issat.medical.calendrier_service.dto;

import tn.issat.medical.calendrier_service.model.AvailabilitySlot;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.UUID;

public record SlotSnapshot(
        UUID slotId,
        UUID doctorId,
        String doctorName,
        OffsetDateTime startTime,
        OffsetDateTime endTime
) {
    public static SlotSnapshot fromEntity(AvailabilitySlot slot, ZoneId clinicZone) {
        return new SlotSnapshot(
                slot.getId(),
                slot.getDoctorId(),
                slot.getDoctorName(),
                slot.getStartTime().atZone(clinicZone).toOffsetDateTime(),
                slot.getEndTime().atZone(clinicZone).toOffsetDateTime()
        );
    }
}
