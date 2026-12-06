package tn.issat.medical.calendrier_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.issat.medical.calendrier_service.model.AvailabilitySlot;

import java.util.UUID;

public interface SlotRepository extends JpaRepository<AvailabilitySlot, UUID>, JpaSpecificationExecutor<AvailabilitySlot> {

    @Modifying(clearAutomatically = true)
    @Query("delete from AvailabilitySlot s where s.id = :id and s.doctorId = :doctorId and s.status = 'AVAILABLE'")
    int deleteIfOwnedAndAvailable(@Param("id") UUID id, @Param("doctorId") UUID doctorId);
}
