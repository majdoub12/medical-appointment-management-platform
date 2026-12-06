package tn.issat.medical.calendrier_service.controller;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import tn.issat.medical.calendrier_service.dto.CreateSlotRequest;
import tn.issat.medical.calendrier_service.dto.GenerateSlotsRequest;
import tn.issat.medical.calendrier_service.dto.GenerateSlotsResponse;
import tn.issat.medical.calendrier_service.dto.SlotResponse;
import tn.issat.medical.calendrier_service.model.SlotStatus;
import tn.issat.medical.calendrier_service.service.SlotService;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/calendars")
public class SlotController {

    private final SlotService slotService;

    public SlotController(SlotService slotService) {
        this.slotService = slotService;
    }

    @PostMapping("/slots")
    public ResponseEntity<SlotResponse> create(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateSlotRequest request
    ) {
        UUID doctorId = UUID.fromString(jwt.getSubject());
        String doctorName = jwt.getClaimAsString("name");
        SlotResponse created = slotService.create(doctorId, doctorName, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @DeleteMapping("/slots/{id}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id
    ) {
        UUID doctorId = UUID.fromString(jwt.getSubject());
        slotService.delete(id, doctorId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/doctors/{doctorId}/slots")
    public ResponseEntity<List<SlotResponse>> list(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID doctorId,
            @RequestParam(required = false) LocalDate date,
            @RequestParam(required = false) SlotStatus status
    ) {
        UUID callerId = UUID.fromString(jwt.getSubject());
        return ResponseEntity.ok(slotService.listSlots(doctorId, date, status, callerId));
    }


    @PostMapping("/slots/generate")
    public ResponseEntity<GenerateSlotsResponse> generate(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody GenerateSlotsRequest request
    ) {
        UUID doctorId = UUID.fromString(jwt.getSubject());
        String doctorName = jwt.getClaimAsString("name");
        GenerateSlotsResponse report = slotService.generate(doctorId, doctorName, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(report);
    }

}
