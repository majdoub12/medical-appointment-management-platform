package tn.issat.medical.rendez_vous_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.issat.medical.rendez_vous_service.model.Appointment;

import java.util.UUID;

public interface AppointmentRepository extends JpaRepository<Appointment, UUID> {
}
