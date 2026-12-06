package tn.issat.medical.calendrier_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.issat.medical.calendrier_service.model.AvailabilitySlot;

import java.util.UUID;

public interface SlotRepository extends JpaRepository<AvailabilitySlot, UUID> {
}
