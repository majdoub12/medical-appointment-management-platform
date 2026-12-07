package tn.issat.medical.rendez_vous_service.client;

import java.time.OffsetDateTime;
import java.util.UUID;

public record SlotSnapshot(
        UUID slotId,
        UUID doctorId,
        String doctorName,
        OffsetDateTime startTime,
        OffsetDateTime endTime
) {
}
