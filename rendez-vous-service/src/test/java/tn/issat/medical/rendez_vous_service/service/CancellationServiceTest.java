package tn.issat.medical.rendez_vous_service.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tn.issat.medical.rendez_vous_service.dto.AppointmentResponse;
import tn.issat.medical.rendez_vous_service.event.AppointmentEventPublisher;
import tn.issat.medical.rendez_vous_service.exception.AppointmentNotCancellableException;
import tn.issat.medical.rendez_vous_service.exception.AppointmentNotFoundException;
import tn.issat.medical.rendez_vous_service.model.Appointment;
import tn.issat.medical.rendez_vous_service.model.AppointmentStatus;
import tn.issat.medical.rendez_vous_service.repository.AppointmentRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CancellationServiceTest {

    private static final ZoneId TUNIS = ZoneId.of("Africa/Tunis");
    private static final Instant NOW = Instant.parse("2026-12-07T08:30:00Z");

    @Mock
    private AppointmentRepository appointmentRepository;

    @Mock
    private SlotReleaser slotReleaser;

    @Mock
    private AppointmentEventPublisher eventPublisher;

    private CancellationService cancellationService;

    private final UUID appointmentId = UUID.randomUUID();
    private final UUID patientId = UUID.randomUUID();
    private final UUID doctorId = UUID.randomUUID();
    private final UUID slotId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(NOW, ZoneOffset.UTC);
        cancellationService = new CancellationService(
                appointmentRepository,
                slotReleaser,
                eventPublisher,
                TUNIS,
                fixedClock
        );
    }

    private Appointment buildAppointment(AppointmentStatus status) {
        Appointment a = new Appointment(
                patientId,
                "pat@mail.com",
                "Jane Doe",
                doctorId,
                "Dr House",
                slotId,
                Instant.parse("2026-12-20T08:00:00Z"),
                Instant.parse("2026-12-20T08:30:00Z"),
                status,
                Instant.parse("2026-12-07T07:00:00Z")
        );
        a.setId(appointmentId);
        if (status == AppointmentStatus.CANCELLED) {
            a.setCancelledAt(NOW);
        }
        return a;
    }

    @Test
    void cancel_byPatientOwner_transitionsBeforeReleasingAndReturnsCancelled() {
        Appointment confirmed = buildAppointment(AppointmentStatus.CONFIRMED);
        Appointment cancelled = buildAppointment(AppointmentStatus.CANCELLED);

        when(appointmentRepository.findById(appointmentId))
                .thenReturn(Optional.of(confirmed))
                .thenReturn(Optional.of(cancelled));
        when(appointmentRepository.transition(appointmentId, AppointmentStatus.CONFIRMED, AppointmentStatus.CANCELLED, NOW))
                .thenReturn(1);
        when(slotReleaser.releaseWithRetry(slotId)).thenReturn(true);

        AppointmentResponse response = cancellationService.cancel(appointmentId, patientId);

        assertEquals(AppointmentStatus.CANCELLED, response.status());
        assertNotNull(response.cancelledAt());

        InOrder inOrder = inOrder(appointmentRepository, slotReleaser);
        inOrder.verify(appointmentRepository).transition(appointmentId, AppointmentStatus.CONFIRMED, AppointmentStatus.CANCELLED, NOW);
        inOrder.verify(slotReleaser).releaseWithRetry(slotId);
        verify(eventPublisher, times(1)).publishCancelled(any(Appointment.class));
    }

    @Test
    void cancel_byDoctorOwner_succeeds() {
        Appointment confirmed = buildAppointment(AppointmentStatus.CONFIRMED);
        Appointment cancelled = buildAppointment(AppointmentStatus.CANCELLED);

        when(appointmentRepository.findById(appointmentId))
                .thenReturn(Optional.of(confirmed))
                .thenReturn(Optional.of(cancelled));
        when(appointmentRepository.transition(appointmentId, AppointmentStatus.CONFIRMED, AppointmentStatus.CANCELLED, NOW))
                .thenReturn(1);
        when(slotReleaser.releaseWithRetry(slotId)).thenReturn(true);

        AppointmentResponse response = cancellationService.cancel(appointmentId, doctorId);

        assertEquals(AppointmentStatus.CANCELLED, response.status());
        verify(slotReleaser, times(1)).releaseWithRetry(slotId);
        verify(eventPublisher, times(1)).publishCancelled(any(Appointment.class));
    }

    @Test
    void cancel_byOutsider_throwsNotFoundWithoutTransitionOrRelease() {
        Appointment confirmed = buildAppointment(AppointmentStatus.CONFIRMED);
        when(appointmentRepository.findById(appointmentId)).thenReturn(Optional.of(confirmed));

        assertThrows(AppointmentNotFoundException.class, () ->
                cancellationService.cancel(appointmentId, UUID.randomUUID())
        );

        verify(appointmentRepository, never()).transition(any(), any(), any(), any());
        verify(slotReleaser, never()).releaseWithRetry(any());
        verify(eventPublisher, never()).publishCancelled(any());
    }

    @Test
    void cancel_whenUnknownId_throwsNotFound() {
        UUID unknown = UUID.randomUUID();
        when(appointmentRepository.findById(unknown)).thenReturn(Optional.empty());

        assertThrows(AppointmentNotFoundException.class, () ->
                cancellationService.cancel(unknown, patientId)
        );

        verify(appointmentRepository, never()).transition(any(), any(), any(), any());
        verify(slotReleaser, never()).releaseWithRetry(any());
        verify(eventPublisher, never()).publishCancelled(any());
    }

    @Test
    void cancel_whenAlreadyCancelled_throwsNotCancellableWithoutRelease() {
        Appointment cancelled = buildAppointment(AppointmentStatus.CANCELLED);
        when(appointmentRepository.findById(appointmentId)).thenReturn(Optional.of(cancelled));

        assertThrows(AppointmentNotCancellableException.class, () ->
                cancellationService.cancel(appointmentId, patientId)
        );

        verify(appointmentRepository, never()).transition(any(), any(), any(), any());
        verify(slotReleaser, never()).releaseWithRetry(any());
        verify(eventPublisher, never()).publishCancelled(any());
    }

    @Test
    void cancel_whenTransitionReturnsZero_throwsNotCancellableWithoutRelease() {
        Appointment confirmed = buildAppointment(AppointmentStatus.CONFIRMED);
        when(appointmentRepository.findById(appointmentId)).thenReturn(Optional.of(confirmed));
        when(appointmentRepository.transition(appointmentId, AppointmentStatus.CONFIRMED, AppointmentStatus.CANCELLED, NOW))
                .thenReturn(0);

        assertThrows(AppointmentNotCancellableException.class, () ->
                cancellationService.cancel(appointmentId, patientId)
        );

        verify(slotReleaser, never()).releaseWithRetry(any());
        verify(eventPublisher, never()).publishCancelled(any());
    }

    @Test
    void cancel_whenSlotReleaserReturnsFalse_stillReturnsCancelledAppointment() {
        Appointment confirmed = buildAppointment(AppointmentStatus.CONFIRMED);
        Appointment cancelled = buildAppointment(AppointmentStatus.CANCELLED);

        when(appointmentRepository.findById(appointmentId))
                .thenReturn(Optional.of(confirmed))
                .thenReturn(Optional.of(cancelled));
        when(appointmentRepository.transition(appointmentId, AppointmentStatus.CONFIRMED, AppointmentStatus.CANCELLED, NOW))
                .thenReturn(1);
        when(slotReleaser.releaseWithRetry(slotId)).thenReturn(false);

        AppointmentResponse response = cancellationService.cancel(appointmentId, patientId);

        assertEquals(AppointmentStatus.CANCELLED, response.status());
        verify(slotReleaser, times(1)).releaseWithRetry(slotId);
        verify(eventPublisher, times(1)).publishCancelled(any(Appointment.class));
    }
}
