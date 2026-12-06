package tn.issat.medical.medecin_service.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.issat.medical.medecin_service.dto.SpecialtyResponse;
import tn.issat.medical.medecin_service.service.MedecinService;

import java.util.List;

@RestController
@RequestMapping("/specialties")
public class SpecialtyController {

    private final MedecinService medecinService;

    public SpecialtyController(MedecinService medecinService) {
        this.medecinService = medecinService;
    }

    @GetMapping
    public ResponseEntity<List<SpecialtyResponse>> listSpecialties() {
        return ResponseEntity.ok(medecinService.listSpecialties());
    }
}
