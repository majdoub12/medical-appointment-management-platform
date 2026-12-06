package tn.issat.medical.calendrier_service.service;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.issat.medical.calendrier_service.dto.*;
import tn.issat.medical.calendrier_service.exception.InvalidSlotException;
import tn.issat.medical.calendrier_service.exception.SlotAlreadyBookedException;
import tn.issat.medical.calendrier_service.exception.SlotNotAvailableException;
import tn.issat.medical.calendrier_service.exception.SlotNotFoundException;
import tn.issat.medical.calendrier_service.model.AvailabilitySlot;
import tn.issat.medical.calendrier_service.model.SlotStatus;
import tn.issat.medical.calendrier_service.repository.SlotRepository;
import tn.issat.medical.calendrier_service.repository.SlotSpecifications;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class SlotService {

    public static final int MAX_GENERATION_DAYS = 31;
    public static final int MAX_CANDIDATES_PER_REQUEST = 1000;

    public record SlotCandidate(Instant start, Instant end) {
    }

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
    public GenerateSlotsResponse generate(UUID doctorId, String doctorName, GenerateSlotsRequest request) {
        List<SlotCandidate> candidates = computeCandidates(request, clinicZone);

        if (candidates.isEmpty()) {
            return new GenerateSlotsResponse(0, 0);
        }

        Instant now = clock.instant();
        int skipped = 0;
        List<SlotCandidate> futureCandidates = new ArrayList<>();

        for (SlotCandidate candidate : candidates) {
            if (!candidate.start().isAfter(now)) {
                skipped++;
            } else {
                futureCandidates.add(candidate);
            }
        }

        if (futureCandidates.isEmpty()) {
            return new GenerateSlotsResponse(0, skipped);
        }

        Instant periodStart = futureCandidates.getFirst().start();
        Instant periodEnd = futureCandidates.getLast().end();

        List<AvailabilitySlot> existingSlots = slotRepository.findOverlappingInPeriod(
                doctorId,
                periodStart,
                periodEnd
        );

        List<AvailabilitySlot> toSave = new ArrayList<>();
        for (SlotCandidate candidate : futureCandidates) {
            boolean conflicts = existingSlots.stream().anyMatch(existing ->
                    existing.getStartTime().isBefore(candidate.end())
                            && existing.getEndTime().isAfter(candidate.start())
            );

            if (conflicts) {
                skipped++;
            } else {
                toSave.add(new AvailabilitySlot(
                        doctorId,
                        doctorName,
                        candidate.start(),
                        candidate.end(),
                        SlotStatus.AVAILABLE
                ));
            }
        }

        if (!toSave.isEmpty()) {
            slotRepository.saveAllAndFlush(toSave);
        }

        return new GenerateSlotsResponse(toSave.size(), skipped);
    }

    public List<SlotCandidate> computeCandidates(GenerateSlotsRequest request, ZoneId zone) {
        if (request.dateFrom().isAfter(request.dateTo())) {
            throw new InvalidSlotException("dateFrom must not be after dateTo");
        }
        if (!request.dayStart().isBefore(request.dayEnd())) {
            throw new InvalidSlotException("dayStart must be before dayEnd");
        }
        if (request.slotMinutes() == null || request.slotMinutes() <= 0) {
            throw new InvalidSlotException("slotMinutes must be positive");
        }

        long inclusiveDays = ChronoUnit.DAYS.between(request.dateFrom(), request.dateTo()) + 1;
        if (inclusiveDays > MAX_GENERATION_DAYS) {
            throw new InvalidSlotException("Date range exceeds maximum of " + MAX_GENERATION_DAYS + " days");
        }

        List<SlotCandidate> candidates = new ArrayList<>();
        int minutes = request.slotMinutes();

        for (LocalDate date = request.dateFrom(); !date.isAfter(request.dateTo()); date = date.plusDays(1)) {
            ZonedDateTime cursor = ZonedDateTime.of(date, request.dayStart(), zone);
            ZonedDateTime limit = ZonedDateTime.of(date, request.dayEnd(), zone);

            while (!cursor.plusMinutes(minutes).isAfter(limit)) {
                ZonedDateTime next = cursor.plusMinutes(minutes);
                candidates.add(new SlotCandidate(cursor.toInstant(), next.toInstant()));

                if (candidates.size() > MAX_CANDIDATES_PER_REQUEST) {
                    throw new InvalidSlotException("Generated candidates exceed maximum of " + MAX_CANDIDATES_PER_REQUEST);
                }

                cursor = next;
            }
        }

        return candidates;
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


    @Transactional
    public SlotSnapshot reserve(UUID id) {
        int updated = slotRepository.reserveIfAvailableAndFuture(
                id,
                SlotStatus.AVAILABLE,
                SlotStatus.BOOKED,
                clock.instant()
        );

        if (updated == 1) {
            AvailabilitySlot slot = slotRepository.findById(id)
                    .orElseThrow(() -> new SlotNotFoundException("Slot not found: " + id));
            return SlotSnapshot.fromEntity(slot, clinicZone);
        }

        if (slotRepository.existsById(id)) {
            throw new SlotNotAvailableException("Slot is not available or has already started: " + id);
        }
        throw new SlotNotFoundException("Slot not found: " + id);
    }

    @Transactional
    public SlotReleaseResponse release(UUID id) {
        int updated = slotRepository.transition(id, SlotStatus.BOOKED, SlotStatus.AVAILABLE);

        if (updated == 1 || slotRepository.existsById(id)) {
            return new SlotReleaseResponse(id, SlotStatus.AVAILABLE);
        }

        throw new SlotNotFoundException("Slot not found: " + id);
    }

}
