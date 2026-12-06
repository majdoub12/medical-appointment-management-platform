package tn.issat.medical.calendrier_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.issat.medical.calendrier_service.model.AvailabilitySlot;
import tn.issat.medical.calendrier_service.model.SlotStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface SlotRepository extends JpaRepository<AvailabilitySlot, UUID>, JpaSpecificationExecutor<AvailabilitySlot> {

    @Modifying(clearAutomatically = true)
    @Query("delete from AvailabilitySlot s where s.id = :id and s.doctorId = :doctorId and s.status = 'AVAILABLE'")
    int deleteIfOwnedAndAvailable(@Param("id") UUID id, @Param("doctorId") UUID doctorId);

    @Modifying(clearAutomatically = true)
    @Query("""
            update AvailabilitySlot s
               set s.status = :to
             where s.id = :id
               and s.status = :from
               and s.startTime > :now
            """)
    int reserveIfAvailableAndFuture(
            @Param("id") UUID id,
            @Param("from") SlotStatus from,
            @Param("to") SlotStatus to,
            @Param("now") Instant now
    );

    @Modifying(clearAutomatically = true)
    @Query("update AvailabilitySlot s set s.status = :to where s.id = :id and s.status = :from")
    int transition(@Param("id") UUID id, @Param("from") SlotStatus from, @Param("to") SlotStatus to);

    @Query("""
            select s from AvailabilitySlot s
            where s.doctorId = :doctorId
              and s.startTime < :periodEnd
              and s.endTime > :periodStart
            """)
    List<AvailabilitySlot> findOverlappingInPeriod(
            @Param("doctorId") UUID doctorId,
            @Param("periodStart") Instant periodStart,
            @Param("periodEnd") Instant periodEnd
    );
}
