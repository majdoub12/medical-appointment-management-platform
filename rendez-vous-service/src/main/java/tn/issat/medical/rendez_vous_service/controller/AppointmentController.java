package tn.issat.medical.rendez_vous_service.controller;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import tn.issat.medical.rendez_vous_service.dto.AppointmentResponse;
import tn.issat.medical.rendez_vous_service.dto.BookAppointmentRequest;
import tn.issat.medical.rendez_vous_service.service.AppointmentQueryService;
import tn.issat.medical.rendez_vous_service.service.BookingService;
import tn.issat.medical.rendez_vous_service.service.CancellationService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/appointments")
public class AppointmentController {

    private final BookingService bookingService;
    private final AppointmentQueryService queryService;
    private final CancellationService cancellationService;

    public AppointmentController(
            BookingService bookingService,
            AppointmentQueryService queryService,
            CancellationService cancellationService
    ) {
        this.bookingService = bookingService;
        this.queryService = queryService;
        this.cancellationService = cancellationService;
    }

    @PostMapping
    public ResponseEntity<AppointmentResponse> book(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody BookAppointmentRequest request
    ) {
        UUID patientId = UUID.fromString(jwt.getSubject());
        String email = jwt.getClaimAsString("email");
        String name = jwt.getClaimAsString("name");

        AppointmentResponse response = bookingService.book(patientId, email, name, request.slotId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/me")
    public ResponseEntity<List<AppointmentResponse>> listMine(@AuthenticationPrincipal Jwt jwt) {
        UUID patientId = UUID.fromString(jwt.getSubject());
        return ResponseEntity.ok(queryService.listForPatient(patientId));
    }

    @GetMapping("/doctor/me")
    public ResponseEntity<List<AppointmentResponse>> listForDoctor(@AuthenticationPrincipal Jwt jwt) {
        UUID doctorId = UUID.fromString(jwt.getSubject());
        return ResponseEntity.ok(queryService.listForDoctor(doctorId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<AppointmentResponse> getById(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id
    ) {
        UUID callerId = UUID.fromString(jwt.getSubject());
        return ResponseEntity.ok(queryService.getForCaller(id, callerId));
    }

    @PatchMapping("/{id}/cancel")
    public ResponseEntity<AppointmentResponse> cancel(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id
    ) {
        UUID callerId = UUID.fromString(jwt.getSubject());
        return ResponseEntity.ok(cancellationService.cancel(id, callerId));
    }
}
