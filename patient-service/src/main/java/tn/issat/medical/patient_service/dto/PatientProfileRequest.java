package tn.issat.medical.patient_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;

import java.time.LocalDate;

public record PatientProfileRequest(
        @NotBlank(message = "First name is required")
        String firstName,

        @NotBlank(message = "Last name is required")
        String lastName,

        @Pattern(regexp = "^\\+?[0-9]{8,15}$", message = "Phone must contain 8 to 15 digits with an optional leading +")
        String phone,

        @Past(message = "Date of birth must be in the past")
        LocalDate dateOfBirth
) {
}
