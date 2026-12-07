package tn.issat.medical.rendez_vous_service.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record BookAppointmentRequest(
        @NotNull(message = "slotId is required")
        UUID slotId
) {
}
