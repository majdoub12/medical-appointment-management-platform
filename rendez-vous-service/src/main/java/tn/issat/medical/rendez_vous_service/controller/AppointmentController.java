package tn.issat.medical.rendez_vous_service.controller;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.issat.medical.rendez_vous_service.dto.AppointmentResponse;
import tn.issat.medical.rendez_vous_service.dto.BookAppointmentRequest;
import tn.issat.medical.rendez_vous_service.service.BookingService;

import java.util.UUID;

@RestController
@RequestMapping("/appointments")
public class AppointmentController {

    private final BookingService bookingService;

    public AppointmentController(BookingService bookingService) {
        this.bookingService = bookingService;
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
}
