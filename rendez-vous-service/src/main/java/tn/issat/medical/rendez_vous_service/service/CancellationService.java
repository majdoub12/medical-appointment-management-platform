package tn.issat.medical.rendez_vous_service.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tn.issat.medical.rendez_vous_service.dto.AppointmentResponse;
import tn.issat.medical.rendez_vous_service.event.AppointmentEventPublisher;
import tn.issat.medical.rendez_vous_service.exception.AppointmentNotCancellableException;
import tn.issat.medical.rendez_vous_service.exception.AppointmentNotFoundException;
import tn.issat.medical.rendez_vous_service.mapper.AppointmentMapper;
import tn.issat.medical.rendez_vous_service.model.Appointment;
import tn.issat.medical.rendez_vous_service.model.AppointmentStatus;
import tn.issat.medical.rendez_vous_service.repository.AppointmentRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;

@Service
public class CancellationService {

    private static final Logger log = LoggerFactory.getLogger(CancellationService.class);

    private final AppointmentRepository appointmentRepository;
    private final SlotReleaser slotReleaser;
    private final AppointmentEventPublisher eventPublisher;
    private final ZoneId clinicZone;
    private final Clock clock;

    public CancellationService(
            AppointmentRepository appointmentRepository,
            SlotReleaser slotReleaser,
            AppointmentEventPublisher eventPublisher,
            ZoneId clinicZone,
            Clock clock
    ) {
        this.appointmentRepository = appointmentRepository;
        this.slotReleaser = slotReleaser;
        this.eventPublisher = eventPublisher;
        this.clinicZone = clinicZone;
        this.clock = clock;
    }

    public AppointmentResponse cancel(UUID id, UUID callerId) {
        Appointment appointment = appointmentRepository.findById(id)
                .filter(a -> a.getPatientId().equals(callerId) || a.getDoctorId().equals(callerId))
                .orElseThrow(() -> new AppointmentNotFoundException("Appointment not found"));

        if (appointment.getStatus() != AppointmentStatus.CONFIRMED) {
            throw new AppointmentNotCancellableException("Appointment is already cancelled or not cancellable");
        }

        // D-18: Cancel the appointment atomically BEFORE releasing the slot.
        // If release fails, the slot stays BOOKED and can be repaired later; releasing first
        // could leave a free slot attached to a still-CONFIRMED appointment (double-booking risk).
        Instant now = clock.instant();
        int updated = appointmentRepository.transition(
                id,
                AppointmentStatus.CONFIRMED,
                AppointmentStatus.CANCELLED,
                now
        );

        if (updated == 0) {
            throw new AppointmentNotCancellableException("Appointment was already cancelled");
        }

        boolean released = slotReleaser.releaseWithRetry(appointment.getSlotId());
        if (!released) {
            log.error(
                    "Appointment cancelled but slot release failed after retries: appointmentId={}, slotId={}",
                    id,
                    appointment.getSlotId()
            );
        }

        Appointment cancelled = appointmentRepository.findById(id)
                .orElseThrow(() -> new AppointmentNotFoundException("Appointment not found"));

        eventPublisher.publishCancelled(cancelled);

        return AppointmentMapper.toResponse(cancelled, clinicZone);
    }
}
