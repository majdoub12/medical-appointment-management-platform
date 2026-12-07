package tn.issat.medical.rendez_vous_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import tn.issat.medical.rendez_vous_service.model.Appointment;
import tn.issat.medical.rendez_vous_service.model.AppointmentStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface AppointmentRepository extends JpaRepository<Appointment, UUID> {
    boolean existsBySlotIdAndStatus(UUID slotId, AppointmentStatus status);
    List<Appointment> findByPatientIdOrderByStartTimeDesc(UUID patientId);
    List<Appointment> findByDoctorIdOrderByStartTimeDesc(UUID doctorId);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("update Appointment a set a.status = :to, a.cancelledAt = :now where a.id = :id and a.status = :from")
    int transition(
            @Param("id") UUID id,
            @Param("from") AppointmentStatus from,
            @Param("to") AppointmentStatus to,
            @Param("now") Instant now
    );
}
