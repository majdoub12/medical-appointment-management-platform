package tn.issat.medical.medecin_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.issat.medical.medecin_service.model.Specialty;

import java.util.Optional;
import java.util.UUID;

public interface SpecialtyRepository extends JpaRepository<Specialty, UUID> {
    boolean existsByName(String name);
    Optional<Specialty> findByName(String name);
}
