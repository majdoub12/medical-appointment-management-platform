package tn.issat.medical.medecin_service.dto;

import tn.issat.medical.medecin_service.model.Specialty;

import java.util.UUID;

public record SpecialtyResponse(
        UUID id,
        String name
) {
    public static SpecialtyResponse fromEntity(Specialty specialty) {
        return new SpecialtyResponse(specialty.getId(), specialty.getName());
    }
}
