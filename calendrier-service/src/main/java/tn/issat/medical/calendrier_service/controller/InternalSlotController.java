package tn.issat.medical.calendrier_service.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.issat.medical.calendrier_service.dto.SlotReleaseResponse;
import tn.issat.medical.calendrier_service.dto.SlotSnapshot;
import tn.issat.medical.calendrier_service.service.SlotService;

import java.util.UUID;

@RestController
@RequestMapping("/internal/slots")
public class InternalSlotController {

    private final SlotService slotService;

    public InternalSlotController(SlotService slotService) {
        this.slotService = slotService;
    }

    @PostMapping("/{id}/reserve")
    public ResponseEntity<SlotSnapshot> reserve(@PathVariable UUID id) {
        return ResponseEntity.ok(slotService.reserve(id));
    }

    @PostMapping("/{id}/release")
    public ResponseEntity<SlotReleaseResponse> release(@PathVariable UUID id) {
        return ResponseEntity.ok(slotService.release(id));
    }
}
