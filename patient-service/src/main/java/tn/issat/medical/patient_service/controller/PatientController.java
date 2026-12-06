package tn.issat.medical.patient_service.controller;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import tn.issat.medical.patient_service.dto.PatientProfileRequest;
import tn.issat.medical.patient_service.dto.PatientProfileResponse;
import tn.issat.medical.patient_service.service.PatientService;

import java.util.UUID;

@RestController
@RequestMapping("/patients")
public class PatientController {

    private final PatientService patientService;

    public PatientController(PatientService patientService) {
        this.patientService = patientService;
    }

    @PutMapping("/me")
    public ResponseEntity<PatientProfileResponse> upsertMe(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody PatientProfileRequest request
    ) {
        UUID authUserId = UUID.fromString(jwt.getSubject());
        return ResponseEntity.ok(patientService.upsert(authUserId, request));
    }

    @GetMapping("/me")
    public ResponseEntity<PatientProfileResponse> getMe(@AuthenticationPrincipal Jwt jwt) {
        UUID authUserId = UUID.fromString(jwt.getSubject());
        return ResponseEntity.ok(patientService.getByAuthUserId(authUserId));
    }
}
