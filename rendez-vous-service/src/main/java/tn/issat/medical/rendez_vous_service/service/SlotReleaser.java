package tn.issat.medical.rendez_vous_service.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tn.issat.medical.rendez_vous_service.client.CalendrierClient;

import java.util.UUID;

@Component
public class SlotReleaser {

    private static final Logger log = LoggerFactory.getLogger(SlotReleaser.class);
    private static final int MAX_RELEASE_ATTEMPTS = 3;

    private final CalendrierClient calendrierClient;
    private final long retryDelayMs;

    public SlotReleaser(
            CalendrierClient calendrierClient,
            @Value("${booking.release-retry-delay-ms:200}") long retryDelayMs
    ) {
        this.calendrierClient = calendrierClient;
        this.retryDelayMs = retryDelayMs;
    }

    public boolean releaseWithRetry(UUID slotId) {
        for (int attempt = 1; attempt <= MAX_RELEASE_ATTEMPTS; attempt++) {
            try {
                calendrierClient.release(slotId);
                return true;
            } catch (Exception ex) {
                log.warn("Slot release attempt {}/{} failed for slotId={}", attempt, MAX_RELEASE_ATTEMPTS, slotId, ex);
                if (attempt < MAX_RELEASE_ATTEMPTS && retryDelayMs > 0) {
                    try {
                        Thread.sleep(retryDelayMs * attempt);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }

        log.error(
                "CRITICAL: Slot release exhausted all {} attempts for slotId={}. Slot remains BOOKED.",
                MAX_RELEASE_ATTEMPTS,
                slotId
        );
        return false;
    }
}
