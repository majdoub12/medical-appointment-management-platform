package tn.issat.medical.medecin_service.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.issat.medical.medecin_service.dto.MedecinProfileRequest;
import tn.issat.medical.medecin_service.dto.MedecinResponse;
import tn.issat.medical.medecin_service.dto.SpecialtyResponse;
import tn.issat.medical.medecin_service.exception.ResourceNotFoundException;
import tn.issat.medical.medecin_service.model.Medecin;
import tn.issat.medical.medecin_service.model.Specialty;
import tn.issat.medical.medecin_service.repository.MedecinRepository;
import tn.issat.medical.medecin_service.repository.SpecialtyRepository;

import java.util.List;
import java.util.UUID;

@Service
public class MedecinService {

    private final MedecinRepository medecinRepository;
    private final SpecialtyRepository specialtyRepository;

    public MedecinService(MedecinRepository medecinRepository, SpecialtyRepository specialtyRepository) {
        this.medecinRepository = medecinRepository;
        this.specialtyRepository = specialtyRepository;
    }

    @Transactional
    public MedecinResponse upsert(UUID authUserId, String email, MedecinProfileRequest request) {
        Specialty specialty = specialtyRepository.findById(request.specialtyId())
                .orElseThrow(() -> new ResourceNotFoundException("Specialty not found: " + request.specialtyId()));

        Medecin medecin = medecinRepository.findByAuthUserId(authUserId)
                .orElseGet(() -> new Medecin(authUserId));

        medecin.setFirstName(request.firstName().trim());
        medecin.setLastName(request.lastName().trim());
        medecin.setEmail(email);
        medecin.setSpecialty(specialty);

        Medecin saved = medecinRepository.save(medecin);
        return MedecinResponse.fromEntity(saved);
    }

    @Transactional(readOnly = true)
    public MedecinResponse getByAuthUserId(UUID authUserId) {
        Medecin medecin = medecinRepository.findByAuthUserId(authUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Doctor profile not found"));

        return MedecinResponse.fromEntity(medecin);
    }

    @Transactional(readOnly = true)
    public List<MedecinResponse> search(String specialtyName) {
        List<Medecin> medecins = (specialtyName == null || specialtyName.isBlank())
                ? medecinRepository.findAll()
                : medecinRepository.findBySpecialtyNameIgnoreCase(specialtyName.trim());

        return medecins.stream()
                .map(MedecinResponse::fromEntity)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<SpecialtyResponse> listSpecialties() {
        return specialtyRepository.findAll().stream()
                .map(SpecialtyResponse::fromEntity)
                .toList();
    }
}
