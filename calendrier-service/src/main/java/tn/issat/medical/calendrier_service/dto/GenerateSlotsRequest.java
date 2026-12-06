package tn.issat.medical.calendrier_service.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalTime;

public record GenerateSlotsRequest(
        @NotNull(message = "dateFrom is required")
        LocalDate dateFrom,

        @NotNull(message = "dateTo is required")
        LocalDate dateTo,

        @NotNull(message = "dayStart is required")
        LocalTime dayStart,

        @NotNull(message = "dayEnd is required")
        LocalTime dayEnd,

        @NotNull(message = "slotMinutes is required")
        @Min(value = 5, message = "slotMinutes must be at least 5")
        @Max(value = 480, message = "slotMinutes must not exceed 480")
        Integer slotMinutes
) {
}
