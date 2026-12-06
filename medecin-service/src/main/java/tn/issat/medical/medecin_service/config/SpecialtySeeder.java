package tn.issat.medical.medecin_service.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import tn.issat.medical.medecin_service.model.Specialty;
import tn.issat.medical.medecin_service.repository.SpecialtyRepository;

import java.util.List;

@Component
public class SpecialtySeeder implements ApplicationRunner {

    private final SpecialtyRepository specialtyRepository;

    public SpecialtySeeder(SpecialtyRepository specialtyRepository) {
        this.specialtyRepository = specialtyRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> defaults = List.of(
                "Médecine générale",
                "Cardiologie",
                "Dermatologie",
                "Pédiatrie",
                "Ophtalmologie"
        );

        for (String name : defaults) {
            if (!specialtyRepository.existsByName(name)) {
                specialtyRepository.save(new Specialty(name));
            }
        }
    }
}
