package tn.issat.medical.calendrier_service.contract;

import io.restassured.module.mockmvc.RestAssuredMockMvc;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.Mockito;
import tn.issat.medical.calendrier_service.controller.InternalSlotController;
import tn.issat.medical.calendrier_service.dto.SlotReleaseResponse;
import tn.issat.medical.calendrier_service.dto.SlotSnapshot;
import tn.issat.medical.calendrier_service.exception.GlobalExceptionHandler;
import tn.issat.medical.calendrier_service.exception.SlotNotAvailableException;
import tn.issat.medical.calendrier_service.exception.SlotNotFoundException;
import tn.issat.medical.calendrier_service.model.SlotStatus;
import tn.issat.medical.calendrier_service.service.SlotService;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.mockito.Mockito.when;

public abstract class ContractBase {

    private static final UUID AVAILABLE_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID DOCTOR_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final UUID BOOKED_ID = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
    private static final UUID UNKNOWN_ID = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");

    @BeforeEach
    void setup() {
        SlotService slotService = Mockito.mock(SlotService.class);

        when(slotService.reserve(AVAILABLE_ID)).thenReturn(new SlotSnapshot(
                AVAILABLE_ID,
                DOCTOR_ID,
                "Dr Test",
                OffsetDateTime.parse("2026-12-20T09:00:00+01:00"),
                OffsetDateTime.parse("2026-12-20T09:30:00+01:00")
        ));

        when(slotService.reserve(BOOKED_ID))
                .thenThrow(new SlotNotAvailableException("Slot is not available: " + BOOKED_ID));

        when(slotService.reserve(UNKNOWN_ID))
                .thenThrow(new SlotNotFoundException("Slot not found: " + UNKNOWN_ID));
        when(slotService.release(AVAILABLE_ID))
                .thenReturn(new SlotReleaseResponse(AVAILABLE_ID, SlotStatus.AVAILABLE));


        RestAssuredMockMvc.standaloneSetup(
                new InternalSlotController(slotService),
                new GlobalExceptionHandler()
        );
    }
}
