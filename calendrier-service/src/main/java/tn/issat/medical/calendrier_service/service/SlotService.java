package tn.issat.medical.calendrier_service.service;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.issat.medical.calendrier_service.dto.CreateSlotRequest;
import tn.issat.medical.calendrier_service.dto.SlotResponse;
import tn.issat.medical.calendrier_service.exception.InvalidSlotException;
import tn.issat.medical.calendrier_service.exception.SlotAlreadyBookedException;
import tn.issat.medical.calendrier_service.exception.SlotNotFoundException;
import tn.issat.medical.calendrier_service.model.AvailabilitySlot;
import tn.issat.medical.calendrier_service.model.SlotStatus;
import tn.issat.medical.calendrier_service.repository.SlotRepository;
import tn.issat.medical.calendrier_service.repository.SlotSpecifications;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

@Service
public class SlotService {

    private final SlotRepository slotRepository;
    private final ZoneId clinicZone;
    private final Clock clock;

    public SlotService(SlotRepository slotRepository, ZoneId clinicZone, Clock clock) {
        this.slotRepository = slotRepository;
        this.clinicZone = clinicZone;
        this.clock = clock;
    }

    @Transactional
    public SlotResponse create(UUID doctorId, String doctorName, CreateSlotRequest request) {
        Instant start = request.startTime().atZone(clinicZone).toInstant();
        Instant end = request.endTime().atZone(clinicZone).toInstant();

        if (!end.isAfter(start)) {
            throw new InvalidSlotException("endTime must be after startTime");
        }
        if (!start.isAfter(clock.instant())) {
            throw new InvalidSlotException("startTime must be in the future");
        }

        AvailabilitySlot slot = new AvailabilitySlot(
                doctorId,
                doctorName,
                start,
                end,
                SlotStatus.AVAILABLE
        );

        AvailabilitySlot saved = slotRepository.saveAndFlush(slot);
        return SlotResponse.fromEntity(saved, clinicZone);
    }

    @Transactional
    public void delete(UUID slotId, UUID doctorId) {
        int deleted = slotRepository.deleteIfOwnedAndAvailable(slotId, doctorId);
        if (deleted == 1) {
            return;
        }

        AvailabilitySlot existing = slotRepository.findById(slotId)
                .filter(s -> s.getDoctorId().equals(doctorId))
                .orElseThrow(() -> new SlotNotFoundException("Slot not found"));

        if (existing.getStatus() == SlotStatus.BOOKED) {
            throw new SlotAlreadyBookedException("Cannot delete a booked slot");
        }
    }

    @Transactional(readOnly = true)
    public List<SlotResponse> listSlots(UUID doctorId, LocalDate date, SlotStatus status, UUID callerId) {
        Instant from = null;
        Instant to = null;
        if (date != null) {
            from = date.atStartOfDay(clinicZone).toInstant();
            to = date.plusDays(1).atStartOfDay(clinicZone).toInstant();
        }

        boolean isOwnerDoctor = doctorId.equals(callerId);
        Instant futureCutoff = isOwnerDoctor ? null : clock.instant();

        Specification<AvailabilitySlot> spec = Specification.where(SlotSpecifications.hasDoctorId(doctorId))
                .and(SlotSpecifications.inRange(from, to))
                .and(SlotSpecifications.hasStatus(status))
                .and(SlotSpecifications.startsAfter(futureCutoff));

        return slotRepository.findAll(spec, Sort.by(Sort.Direction.ASC, "startTime"))
                .stream()
                .map(slot -> SlotResponse.fromEntity(slot, clinicZone))
                .toList();
    }
}
