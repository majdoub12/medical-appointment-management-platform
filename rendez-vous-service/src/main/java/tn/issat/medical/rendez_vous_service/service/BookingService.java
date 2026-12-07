package tn.issat.medical.rendez_vous_service.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tn.issat.medical.rendez_vous_service.client.CalendrierClient;
import tn.issat.medical.rendez_vous_service.client.SlotSnapshot;
import tn.issat.medical.rendez_vous_service.dto.AppointmentResponse;
import tn.issat.medical.rendez_vous_service.exception.BookingFailedException;
import tn.issat.medical.rendez_vous_service.exception.SlotUnavailableException;
import tn.issat.medical.rendez_vous_service.mapper.AppointmentMapper;
import tn.issat.medical.rendez_vous_service.model.Appointment;
import tn.issat.medical.rendez_vous_service.model.AppointmentStatus;
import tn.issat.medical.rendez_vous_service.repository.AppointmentRepository;

import java.time.Clock;
import java.time.ZoneId;
import java.util.UUID;

@Service
public class BookingService {

    private static final Logger log = LoggerFactory.getLogger(BookingService.class);
    private static final int MAX_RELEASE_ATTEMPTS = 3;

    private final CalendrierClient calendrierClient;
    private final AppointmentRepository appointmentRepository;
    private final ZoneId clinicZone;
    private final Clock clock;
    private final long retryDelayMs;

    public BookingService(
            CalendrierClient calendrierClient,
            AppointmentRepository appointmentRepository,
            ZoneId clinicZone,
            Clock clock,
            @Value("${booking.release-retry-delay-ms:200}") long retryDelayMs
    ) {
        this.calendrierClient = calendrierClient;
        this.appointmentRepository = appointmentRepository;
        this.clinicZone = clinicZone;
        this.clock = clock;
        this.retryDelayMs = retryDelayMs;
    }

    public AppointmentResponse book(UUID patientId, String patientEmail, String patientName, UUID slotId) {
        SlotSnapshot snapshot = calendrierClient.reserve(slotId);

        Appointment appointment = new Appointment(
                patientId,
                patientEmail,
                patientName,
                snapshot.doctorId(),
                snapshot.doctorName(),
                snapshot.slotId(),
                snapshot.startTime().toInstant(),
                snapshot.endTime().toInstant(),
                AppointmentStatus.CONFIRMED,
                clock.instant()
        );

        Appointment saved;
        try {
            saved = appointmentRepository.save(appointment);
        } catch (Exception ex) {
            if (appointmentRepository.existsBySlotIdAndStatus(slotId, AppointmentStatus.CONFIRMED)) {
                throw new SlotUnavailableException("Slot is already booked by another confirmed appointment: " + slotId);
            }

            log.warn("Failed to persist appointment for slotId={}, initiating compensation release", slotId, ex);
            releaseWithRetry(slotId);
            throw new BookingFailedException("Failed to persist appointment for slotId=" + slotId, ex);
        }

        // Phase 6: Publish AppointmentConfirmedEvent to RabbitMQ here

        return AppointmentMapper.toResponse(saved, clinicZone);
    }

    public boolean releaseWithRetry(UUID slotId) {
        for (int attempt = 1; attempt <= MAX_RELEASE_ATTEMPTS; attempt++) {
            try {
                calendrierClient.release(slotId);
                return true;
            } catch (Exception ex) {
                log.warn("Compensation release attempt {}/{} failed for slotId={}", attempt, MAX_RELEASE_ATTEMPTS, slotId, ex);
                if (attempt < MAX_RELEASE_ATTEMPTS && retryDelayMs > 0) {
                    try {
                        Thread.sleep(retryDelayMs * attempt);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }

        log.error(
                "CRITICAL: Compensation release exhausted all {} attempts for slotId={}. Slot remains BOOKED without a confirmed appointment.",
                MAX_RELEASE_ATTEMPTS,
                slotId
        );
        return false;
    }
}
