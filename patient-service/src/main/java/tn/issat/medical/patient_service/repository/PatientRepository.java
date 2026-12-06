package tn.issat.medical.patient_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.issat.medical.patient_service.model.Patient;

import java.util.Optional;
import java.util.UUID;

public interface PatientRepository extends JpaRepository<Patient, UUID> {
    Optional<Patient> findByAuthUserId(UUID authUserId);
}
