package tn.issat.medical.medecin_service.dto;

import tn.issat.medical.medecin_service.model.Medecin;

import java.util.UUID;

public record MedecinResponse(
        UUID id,
        UUID authUserId,
        String firstName,
        String lastName,
        String email,
        SpecialtyResponse specialty
) {
    public static MedecinResponse fromEntity(Medecin medecin) {
        return new MedecinResponse(
                medecin.getId(),
                medecin.getAuthUserId(),
                medecin.getFirstName(),
                medecin.getLastName(),
                medecin.getEmail(),
                SpecialtyResponse.fromEntity(medecin.getSpecialty())
        );
    }
}
