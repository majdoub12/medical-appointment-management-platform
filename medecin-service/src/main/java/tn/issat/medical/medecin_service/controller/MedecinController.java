package tn.issat.medical.medecin_service.controller;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import tn.issat.medical.medecin_service.dto.MedecinProfileRequest;
import tn.issat.medical.medecin_service.dto.MedecinResponse;
import tn.issat.medical.medecin_service.service.MedecinService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/doctors")
public class MedecinController {

    private final MedecinService medecinService;

    public MedecinController(MedecinService medecinService) {
        this.medecinService = medecinService;
    }

    @PutMapping("/me")
    public ResponseEntity<MedecinResponse> upsertMe(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody MedecinProfileRequest request
    ) {
        UUID authUserId = UUID.fromString(jwt.getSubject());
        String email = jwt.getClaimAsString("email");
        return ResponseEntity.ok(medecinService.upsert(authUserId, email, request));
    }

    @GetMapping("/me")
    public ResponseEntity<MedecinResponse> getMe(@AuthenticationPrincipal Jwt jwt) {
        UUID authUserId = UUID.fromString(jwt.getSubject());
        return ResponseEntity.ok(medecinService.getByAuthUserId(authUserId));
    }

    @GetMapping
    public ResponseEntity<List<MedecinResponse>> search(
            @RequestParam(name = "specialty", required = false) String specialty
    ) {
        return ResponseEntity.ok(medecinService.search(specialty));
    }

    @GetMapping("/{authUserId}")
    public ResponseEntity<MedecinResponse> getByAuthUserId(@PathVariable UUID authUserId) {
        return ResponseEntity.ok(medecinService.getByAuthUserId(authUserId));
    }
}
