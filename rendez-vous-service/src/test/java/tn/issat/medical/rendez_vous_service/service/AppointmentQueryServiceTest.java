package tn.issat.medical.rendez_vous_service.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tn.issat.medical.rendez_vous_service.dto.AppointmentResponse;
import tn.issat.medical.rendez_vous_service.exception.AppointmentNotFoundException;
import tn.issat.medical.rendez_vous_service.mapper.AppointmentMapper;
import tn.issat.medical.rendez_vous_service.model.Appointment;
import tn.issat.medical.rendez_vous_service.model.AppointmentStatus;
import tn.issat.medical.rendez_vous_service.repository.AppointmentRepository;

import java.lang.reflect.RecordComponent;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AppointmentQueryServiceTest {

    private static final ZoneId TUNIS = ZoneId.of("Africa/Tunis");

    @Mock
    private AppointmentRepository appointmentRepository;

    private AppointmentQueryService queryService;

    private final UUID appointmentId = UUID.randomUUID();
    private final UUID patientId = UUID.randomUUID();
    private final UUID doctorId = UUID.randomUUID();
    private final UUID slotId = UUID.randomUUID();

    private Appointment sampleAppointment;

    @BeforeEach
    void setUp() {
        queryService = new AppointmentQueryService(appointmentRepository, TUNIS);

        sampleAppointment = new Appointment(
                patientId,
                "secret.patient@mail.com",
                "Jane Doe",
                doctorId,
                "Dr House",
                slotId,
                Instant.parse("2026-12-20T08:00:00Z"),
                Instant.parse("2026-12-20T08:30:00Z"),
                AppointmentStatus.CONFIRMED,
                Instant.parse("2026-12-07T07:00:00Z")
        );
        sampleAppointment.setId(appointmentId);
    }

    @Test
    void getForCaller_whenPatient_returnsAppointment() {
        when(appointmentRepository.findById(appointmentId)).thenReturn(Optional.of(sampleAppointment));

        AppointmentResponse response = queryService.getForCaller(appointmentId, patientId);

        assertEquals(appointmentId, response.id());
        assertEquals("Jane Doe", response.patientName());
    }

    @Test
    void getForCaller_whenDoctor_returnsAppointment() {
        when(appointmentRepository.findById(appointmentId)).thenReturn(Optional.of(sampleAppointment));

        AppointmentResponse response = queryService.getForCaller(appointmentId, doctorId);

        assertEquals(appointmentId, response.id());
        assertEquals("Dr House", response.doctorName());
    }

    @Test
    void getForCaller_whenOutsider_throwsAppointmentNotFoundException() {
        when(appointmentRepository.findById(appointmentId)).thenReturn(Optional.of(sampleAppointment));
        UUID strangerId = UUID.randomUUID();

        assertThrows(AppointmentNotFoundException.class, () ->
                queryService.getForCaller(appointmentId, strangerId)
        );
    }

    @Test
    void getForCaller_whenUnknownId_throwsAppointmentNotFoundException() {
        UUID unknownId = UUID.randomUUID();
        when(appointmentRepository.findById(unknownId)).thenReturn(Optional.empty());

        assertThrows(AppointmentNotFoundException.class, () ->
                queryService.getForCaller(unknownId, patientId)
        );
    }

    @Test
    void listForPatient_callsOnlyPatientQuery_andIncludesCancelled() {
        Appointment cancelled = new Appointment(
                patientId,
                "secret.patient@mail.com",
                "Jane Doe",
                doctorId,
                "Dr House",
                UUID.randomUUID(),
                Instant.parse("2026-12-19T08:00:00Z"),
                Instant.parse("2026-12-19T08:30:00Z"),
                AppointmentStatus.CANCELLED,
                Instant.parse("2026-12-06T07:00:00Z")
        );
        cancelled.setId(UUID.randomUUID());
        cancelled.setCancelledAt(Instant.parse("2026-12-06T09:00:00Z"));

        when(appointmentRepository.findByPatientIdOrderByStartTimeDesc(patientId))
                .thenReturn(List.of(sampleAppointment, cancelled));

        List<AppointmentResponse> results = queryService.listForPatient(patientId);

        assertEquals(2, results.size());
        assertEquals(AppointmentStatus.CONFIRMED, results.get(0).status());
        assertEquals(AppointmentStatus.CANCELLED, results.get(1).status());
        verify(appointmentRepository, times(1)).findByPatientIdOrderByStartTimeDesc(patientId);
        verify(appointmentRepository, never()).findByDoctorIdOrderByStartTimeDesc(any());
    }

    @Test
    void mapper_convertsTimesToClinicZone_andExcludesPatientEmail() {
        AppointmentResponse response = AppointmentMapper.toResponse(sampleAppointment, TUNIS);

        assertEquals(OffsetDateTime.parse("2026-12-20T09:00:00+01:00"), response.startTime());
        assertEquals(OffsetDateTime.parse("2026-12-20T09:30:00+01:00"), response.endTime());

        boolean hasEmailField = Arrays.stream(AppointmentResponse.class.getRecordComponents())
                .map(RecordComponent::getName)
                .anyMatch(name -> name.toLowerCase().contains("email"));
        assertFalse(hasEmailField, "AppointmentResponse must not contain any email field");
    }
}
