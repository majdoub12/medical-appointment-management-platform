package tn.issat.medical.calendrier_service.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tn.issat.medical.calendrier_service.dto.GenerateSlotsRequest;
import tn.issat.medical.calendrier_service.exception.InvalidSlotException;
import tn.issat.medical.calendrier_service.repository.SlotRepository;
import tn.issat.medical.calendrier_service.service.SlotService.SlotCandidate;

import java.time.*;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class SlotServiceTest {

    private static final ZoneId TUNIS = ZoneId.of("Africa/Tunis");

    @Mock
    private SlotRepository slotRepository;

    private SlotService slotService;

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-01T08:00:00Z"), ZoneOffset.UTC);
        slotService = new SlotService(slotRepository, TUNIS, fixedClock);
    }

    @Test
    void oneDay_exactFit_returnsSixCandidates() {
        var req = new GenerateSlotsRequest(
                LocalDate.of(2026, 12, 10),
                LocalDate.of(2026, 12, 10),
                LocalTime.of(9, 0),
                LocalTime.of(12, 0),
                30
        );

        List<SlotCandidate> result = slotService.computeCandidates(req, TUNIS);

        assertEquals(6, result.size());
        assertEquals(ZonedDateTime.of(2026, 12, 10, 9, 0, 0, 0, TUNIS).toInstant(), result.getFirst().start());
        assertEquals(ZonedDateTime.of(2026, 12, 10, 12, 0, 0, 0, TUNIS).toInstant(), result.getLast().end());
    }

    @Test
    void partialRemainder_isDropped() {
        var req = new GenerateSlotsRequest(
                LocalDate.of(2026, 12, 10),
                LocalDate.of(2026, 12, 10),
                LocalTime.of(9, 0),
                LocalTime.of(11, 45),
                30
        );

        List<SlotCandidate> result = slotService.computeCandidates(req, TUNIS);

        assertEquals(5, result.size());
        assertEquals(ZonedDateTime.of(2026, 12, 10, 11, 30, 0, 0, TUNIS).toInstant(), result.getLast().end());
    }

    @Test
    void slotLengthEqualsWindow_returnsOneCandidate() {
        var req = new GenerateSlotsRequest(
                LocalDate.of(2026, 12, 10),
                LocalDate.of(2026, 12, 10),
                LocalTime.of(9, 0),
                LocalTime.of(12, 0),
                180
        );

        List<SlotCandidate> result = slotService.computeCandidates(req, TUNIS);

        assertEquals(1, result.size());
    }

    @Test
    void slotLengthExceedsWindow_returnsZeroCandidates() {
        var req = new GenerateSlotsRequest(
                LocalDate.of(2026, 12, 10),
                LocalDate.of(2026, 12, 10),
                LocalTime.of(9, 0),
                LocalTime.of(12, 0),
                240
        );

        List<SlotCandidate> result = slotService.computeCandidates(req, TUNIS);

        assertTrue(result.isEmpty());
    }

    @Test
    void fiveDaysInclusive_returnsThirtyContiguousCandidates() {
        var req = new GenerateSlotsRequest(
                LocalDate.of(2026, 12, 10),
                LocalDate.of(2026, 12, 14),
                LocalTime.of(9, 0),
                LocalTime.of(12, 0),
                30
        );

        List<SlotCandidate> result = slotService.computeCandidates(req, TUNIS);

        assertEquals(30, result.size());

        // Verify consecutive candidates within the first day touch cleanly
        for (int i = 0; i < 5; i++) {
            assertEquals(result.get(i).end(), result.get(i + 1).start());
        }
    }

    @Test
    void validationRules_rejectInvalidInputs() {
        // Inverted dates
        var invertedDates = new GenerateSlotsRequest(
                LocalDate.of(2026, 12, 15),
                LocalDate.of(2026, 12, 10),
                LocalTime.of(9, 0),
                LocalTime.of(12, 0),
                30
        );
        assertThrows(InvalidSlotException.class, () -> slotService.computeCandidates(invertedDates, TUNIS));

        // Inverted times
        var invertedTimes = new GenerateSlotsRequest(
                LocalDate.of(2026, 12, 10),
                LocalDate.of(2026, 12, 10),
                LocalTime.of(12, 0),
                LocalTime.of(9, 0),
                30
        );
        assertThrows(InvalidSlotException.class, () -> slotService.computeCandidates(invertedTimes, TUNIS));

        // Range > 31 days
        var tooManyDays = new GenerateSlotsRequest(
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2027, 1, 5),
                LocalTime.of(9, 0),
                LocalTime.of(10, 0),
                30
        );
        assertThrows(InvalidSlotException.class, () -> slotService.computeCandidates(tooManyDays, TUNIS));

        // Total candidates > 1000 (20 days * 60 slots/day = 1200)
        var tooManySlots = new GenerateSlotsRequest(
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 20),
                LocalTime.of(8, 0),
                LocalTime.of(18, 0),
                10
        );
        assertThrows(InvalidSlotException.class, () -> slotService.computeCandidates(tooManySlots, TUNIS));
    }
}
