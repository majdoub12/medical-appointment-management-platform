package tn.issat.medical.patient_service.dto;

import tn.issat.medical.patient_service.model.Patient;

import java.time.LocalDate;
import java.util.UUID;

public record PatientProfileResponse(
        UUID id,
        UUID authUserId,
        String firstName,
        String lastName,
        String phone,
        LocalDate dateOfBirth
) {
    public static PatientProfileResponse fromEntity(Patient patient) {
        return new PatientProfileResponse(
                patient.getId(),
                patient.getAuthUserId(),
                patient.getFirstName(),
                patient.getLastName(),
                patient.getPhone(),
                patient.getDateOfBirth()
        );
    }
}
