package tn.issat.medical.patient_service.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.issat.medical.patient_service.dto.PatientProfileRequest;
import tn.issat.medical.patient_service.dto.PatientProfileResponse;
import tn.issat.medical.patient_service.exception.ProfileNotFoundException;
import tn.issat.medical.patient_service.model.Patient;
import tn.issat.medical.patient_service.repository.PatientRepository;

import java.util.UUID;

@Service
public class PatientService {

    private final PatientRepository patientRepository;

    public PatientService(PatientRepository patientRepository) {
        this.patientRepository = patientRepository;
    }

    @Transactional
    public PatientProfileResponse upsert(UUID authUserId, PatientProfileRequest request) {
        Patient patient = patientRepository.findByAuthUserId(authUserId)
                .orElseGet(() -> new Patient(authUserId));

        patient.setFirstName(request.firstName().trim());
        patient.setLastName(request.lastName().trim());
        patient.setPhone(request.phone() != null ? request.phone().trim() : null);
        patient.setDateOfBirth(request.dateOfBirth());

        Patient saved = patientRepository.save(patient);
        return PatientProfileResponse.fromEntity(saved);
    }

    @Transactional(readOnly = true)
    public PatientProfileResponse getByAuthUserId(UUID authUserId) {
        Patient patient = patientRepository.findByAuthUserId(authUserId)
                .orElseThrow(() -> new ProfileNotFoundException("Patient profile not found"));

        return PatientProfileResponse.fromEntity(patient);
    }
}
