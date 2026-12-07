package tn.issat.medical.rendez_vous_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.issat.medical.rendez_vous_service.model.Appointment;
import tn.issat.medical.rendez_vous_service.model.AppointmentStatus;

import java.util.List;
import java.util.UUID;

public interface AppointmentRepository extends JpaRepository<Appointment, UUID> {
    boolean existsBySlotIdAndStatus(UUID slotId, AppointmentStatus status);
    List<Appointment> findByPatientIdOrderByStartTimeDesc(UUID patientId);
    List<Appointment> findByDoctorIdOrderByStartTimeDesc(UUID doctorId);
}
