package tn.issat.medical.notification_service.consumer;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ProcessedEventsTest {

    @Test
    void lruEviction_withLimitThreeAndFourInserts_evictsOldestEntry() {
        ProcessedEvents cache = new ProcessedEvents(3);

        UUID id1 = UUID.randomUUID();
        UUID id2 = UUID.randomUUID();
        UUID id3 = UUID.randomUUID();
        UUID id4 = UUID.randomUUID();

        cache.markProcessed(id1);
        cache.markProcessed(id2);
        cache.markProcessed(id3);
        cache.markProcessed(id4);

        assertFalse(cache.isProcessed(id1), "Oldest entry (id1) should be evicted");
        assertTrue(cache.isProcessed(id2));
        assertTrue(cache.isProcessed(id3));
        assertTrue(cache.isProcessed(id4));
    }
}
