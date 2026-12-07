package tn.issat.medical.rendez_vous_service.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tn.issat.medical.rendez_vous_service.client.CalendrierClient;
import tn.issat.medical.rendez_vous_service.client.SlotSnapshot;
import tn.issat.medical.rendez_vous_service.dto.AppointmentResponse;
import tn.issat.medical.rendez_vous_service.event.AppointmentEventPublisher;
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

    private final CalendrierClient calendrierClient;
    private final AppointmentRepository appointmentRepository;
    private final SlotReleaser slotReleaser;
    private final AppointmentEventPublisher eventPublisher;
    private final ZoneId clinicZone;
    private final Clock clock;

    public BookingService(
            CalendrierClient calendrierClient,
            AppointmentRepository appointmentRepository,
            SlotReleaser slotReleaser,
            AppointmentEventPublisher eventPublisher,
            ZoneId clinicZone,
            Clock clock
    ) {
        this.calendrierClient = calendrierClient;
        this.appointmentRepository = appointmentRepository;
        this.slotReleaser = slotReleaser;
        this.eventPublisher = eventPublisher;
        this.clinicZone = clinicZone;
        this.clock = clock;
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
            slotReleaser.releaseWithRetry(slotId);
            throw new BookingFailedException("Failed to persist appointment for slotId=" + slotId, ex);
        }

        eventPublisher.publishCreated(saved);

        return AppointmentMapper.toResponse(saved, clinicZone);
    }
}
