package tn.issat.medical.calendrier_service.repository;

import org.springframework.data.jpa.domain.Specification;
import tn.issat.medical.calendrier_service.model.AvailabilitySlot;
import tn.issat.medical.calendrier_service.model.SlotStatus;

import java.time.Instant;
import java.util.UUID;

public final class SlotSpecifications {

    private SlotSpecifications() {
    }

    public static Specification<AvailabilitySlot> hasDoctorId(UUID doctorId) {
        return (root, query, cb) -> cb.equal(root.get("doctorId"), doctorId);
    }

    public static Specification<AvailabilitySlot> inRange(Instant from, Instant to) {
        return (root, query, cb) -> {
            if (from == null || to == null) {
                return cb.conjunction();
            }
            return cb.and(
                    cb.greaterThanOrEqualTo(root.get("startTime"), from),
                    cb.lessThan(root.get("startTime"), to)
            );
        };
    }

    public static Specification<AvailabilitySlot> hasStatus(SlotStatus status) {
        return (root, query, cb) -> {
            if (status == null) {
                return cb.conjunction();
            }
            return cb.equal(root.get("status"), status);
        };
    }

    public static Specification<AvailabilitySlot> startsAfter(Instant cutoff) {
        return (root, query, cb) -> {
            if (cutoff == null) {
                return cb.conjunction();
            }
            return cb.greaterThan(root.get("startTime"), cutoff);
        };
    }
}
