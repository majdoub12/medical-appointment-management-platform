package tn.issat.medical.rendez_vous_service.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tn.issat.medical.rendez_vous_service.client.CalendrierClient;
import tn.issat.medical.rendez_vous_service.client.SlotSnapshot;
import tn.issat.medical.rendez_vous_service.dto.AppointmentResponse;
import tn.issat.medical.rendez_vous_service.event.AppointmentEventPublisher;
import tn.issat.medical.rendez_vous_service.exception.BookingFailedException;
import tn.issat.medical.rendez_vous_service.exception.CalendrierUnavailableException;
import tn.issat.medical.rendez_vous_service.exception.SlotNotFoundException;
import tn.issat.medical.rendez_vous_service.exception.SlotUnavailableException;
import tn.issat.medical.rendez_vous_service.model.Appointment;
import tn.issat.medical.rendez_vous_service.model.AppointmentStatus;
import tn.issat.medical.rendez_vous_service.repository.AppointmentRepository;

import java.time.*;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    private static final ZoneId TUNIS = ZoneId.of("Africa/Tunis");
    private static final Instant NOW = Instant.parse("2026-12-01T08:00:00Z");

    @Mock
    private CalendrierClient calendrierClient;

    @Mock
    private AppointmentRepository appointmentRepository;

    @Mock
    private AppointmentEventPublisher eventPublisher;

    private BookingService bookingService;

    private final UUID patientId = UUID.randomUUID();
    private final UUID doctorId = UUID.randomUUID();
    private final UUID slotId = UUID.randomUUID();
    private final SlotSnapshot snapshot = new SlotSnapshot(
            slotId,
            doctorId,
            "Dr House",
            OffsetDateTime.parse("2026-12-20T09:00:00+01:00"),
            OffsetDateTime.parse("2026-12-20T09:30:00+01:00")
    );

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(NOW, ZoneOffset.UTC);
        SlotReleaser slotReleaser = new SlotReleaser(calendrierClient, 0L);
        bookingService = new BookingService(
                calendrierClient,
                appointmentRepository,
                slotReleaser,
                eventPublisher,
                TUNIS,
                fixedClock
        );
    }

    @Test
    void book_reserveOkAndSaveOk_returnsConfirmedAppointment() {
        when(calendrierClient.reserve(slotId)).thenReturn(snapshot);
        when(appointmentRepository.save(any(Appointment.class))).thenAnswer(inv -> {
            Appointment a = inv.getArgument(0);
            a.setId(UUID.randomUUID());
            return a;
        });

        AppointmentResponse response = bookingService.book(patientId, "pat@mail.com", "Jane Doe", slotId);

        assertNotNull(response.id());
        assertEquals(slotId, response.slotId());
        assertEquals(patientId, response.patientId());
        assertEquals(doctorId, response.doctorId());
        assertEquals("Dr House", response.doctorName());
        assertEquals(AppointmentStatus.CONFIRMED, response.status());
        verify(calendrierClient, never()).release(any());
        verify(eventPublisher, times(1)).publishCreated(any(Appointment.class));
    }

    @Test
    void book_reserveThrowsSlotUnavailable_neverSavesOrReleases() {
        when(calendrierClient.reserve(slotId)).thenThrow(new SlotUnavailableException("Already booked"));

        assertThrows(SlotUnavailableException.class, () ->
                bookingService.book(patientId, "pat@mail.com", "Jane Doe", slotId)
        );

        verify(appointmentRepository, never()).save(any());
        verify(calendrierClient, never()).release(any());
        verify(eventPublisher, never()).publishCreated(any());
    }

    @Test
    void book_reserveThrowsSlotNotFound_neverSavesOrReleases() {
        when(calendrierClient.reserve(slotId)).thenThrow(new SlotNotFoundException("Not found"));

        assertThrows(SlotNotFoundException.class, () ->
                bookingService.book(patientId, "pat@mail.com", "Jane Doe", slotId)
        );

        verify(appointmentRepository, never()).save(any());
        verify(calendrierClient, never()).release(any());
        verify(eventPublisher, never()).publishCreated(any());
    }

    @Test
    void book_reserveThrowsCalendrierUnavailable_neverSavesOrReleases() {
        when(calendrierClient.reserve(slotId)).thenThrow(new CalendrierUnavailableException("Down"));

        assertThrows(CalendrierUnavailableException.class, () ->
                bookingService.book(patientId, "pat@mail.com", "Jane Doe", slotId)
        );

        verify(appointmentRepository, never()).save(any());
        verify(calendrierClient, never()).release(any());
        verify(eventPublisher, never()).publishCreated(any());
    }

    @Test
    void book_saveThrowsAndNoConfirmedExists_releasesOnceAndThrowsBookingFailed() {
        when(calendrierClient.reserve(slotId)).thenReturn(snapshot);
        when(appointmentRepository.save(any())).thenThrow(new RuntimeException("DB write error"));
        when(appointmentRepository.existsBySlotIdAndStatus(slotId, AppointmentStatus.CONFIRMED)).thenReturn(false);

        assertThrows(BookingFailedException.class, () ->
                bookingService.book(patientId, "pat@mail.com", "Jane Doe", slotId)
        );

        verify(calendrierClient, times(1)).release(slotId);
        verify(eventPublisher, never()).publishCreated(any());
    }

    @Test
    void book_saveThrowsAndReleaseFailsTwiceThenSucceeds_retriesThreeTimesAndThrowsBookingFailed() {
        when(calendrierClient.reserve(slotId)).thenReturn(snapshot);
        when(appointmentRepository.save(any())).thenThrow(new RuntimeException("DB write error"));
        when(appointmentRepository.existsBySlotIdAndStatus(slotId, AppointmentStatus.CONFIRMED)).thenReturn(false);

        doThrow(new CalendrierUnavailableException("Attempt 1"))
                .doThrow(new CalendrierUnavailableException("Attempt 2"))
                .doNothing()
                .when(calendrierClient).release(slotId);

        assertThrows(BookingFailedException.class, () ->
                bookingService.book(patientId, "pat@mail.com", "Jane Doe", slotId)
        );

        verify(calendrierClient, times(3)).release(slotId);
        verify(eventPublisher, never()).publishCreated(any());
    }

    @Test
    void book_saveThrowsAndReleaseAlwaysFails_exhaustsThreeAttemptsAndThrowsBookingFailed() {
        when(calendrierClient.reserve(slotId)).thenReturn(snapshot);
        when(appointmentRepository.save(any())).thenThrow(new RuntimeException("DB write error"));
        when(appointmentRepository.existsBySlotIdAndStatus(slotId, AppointmentStatus.CONFIRMED)).thenReturn(false);

        doThrow(new CalendrierUnavailableException("Always down"))
                .when(calendrierClient).release(slotId);

        assertThrows(BookingFailedException.class, () ->
                bookingService.book(patientId, "pat@mail.com", "Jane Doe", slotId)
        );

        verify(calendrierClient, times(3)).release(slotId);
        verify(eventPublisher, never()).publishCreated(any());
    }

    @Test
    void book_saveThrowsAndConfirmedAppointmentAlreadyExists_doesNotReleaseAndThrowsSlotUnavailable() {
        when(calendrierClient.reserve(slotId)).thenReturn(snapshot);
        when(appointmentRepository.save(any())).thenThrow(new RuntimeException("Unique index violation"));
        when(appointmentRepository.existsBySlotIdAndStatus(slotId, AppointmentStatus.CONFIRMED)).thenReturn(true);

        assertThrows(SlotUnavailableException.class, () ->
                bookingService.book(patientId, "pat@mail.com", "Jane Doe", slotId)
        );

        verify(calendrierClient, never()).release(any());
        verify(eventPublisher, never()).publishCreated(any());
    }
}
