package tn.issat.medical.calendrier_service.dto;

import tn.issat.medical.calendrier_service.model.SlotStatus;

import java.util.UUID;

public record SlotReleaseResponse(
        UUID slotId,
        SlotStatus status
) {
}
