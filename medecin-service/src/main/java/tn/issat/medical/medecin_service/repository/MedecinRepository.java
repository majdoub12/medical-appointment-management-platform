package tn.issat.medical.medecin_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.issat.medical.medecin_service.model.Medecin;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MedecinRepository extends JpaRepository<Medecin, UUID> {
    Optional<Medecin> findByAuthUserId(UUID authUserId);
    List<Medecin> findBySpecialtyId(UUID specialtyId);
    List<Medecin> findBySpecialtyNameIgnoreCase(String specialtyName);
}
