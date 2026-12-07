package tn.issat.medical.rendez_vous_service.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.issat.medical.rendez_vous_service.dto.AppointmentResponse;
import tn.issat.medical.rendez_vous_service.exception.AppointmentNotFoundException;
import tn.issat.medical.rendez_vous_service.mapper.AppointmentMapper;
import tn.issat.medical.rendez_vous_service.model.Appointment;
import tn.issat.medical.rendez_vous_service.repository.AppointmentRepository;

import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class AppointmentQueryService {

    private final AppointmentRepository appointmentRepository;
    private final ZoneId clinicZone;

    public AppointmentQueryService(AppointmentRepository appointmentRepository, ZoneId clinicZone) {
        this.appointmentRepository = appointmentRepository;
        this.clinicZone = clinicZone;
    }

    public List<AppointmentResponse> listForPatient(UUID patientId) {
        return appointmentRepository.findByPatientIdOrderByStartTimeDesc(patientId)
                .stream()
                .map(appointment -> AppointmentMapper.toResponse(appointment, clinicZone))
                .toList();
    }

    public List<AppointmentResponse> listForDoctor(UUID doctorId) {
        return appointmentRepository.findByDoctorIdOrderByStartTimeDesc(doctorId)
                .stream()
                .map(appointment -> AppointmentMapper.toResponse(appointment, clinicZone))
                .toList();
    }

    public AppointmentResponse getForCaller(UUID id, UUID callerId) {
        Appointment appointment = appointmentRepository.findById(id)
                .filter(a -> a.getPatientId().equals(callerId) || a.getDoctorId().equals(callerId))
                .orElseThrow(() -> new AppointmentNotFoundException("Appointment not found"));

        return AppointmentMapper.toResponse(appointment, clinicZone);
    }
}
