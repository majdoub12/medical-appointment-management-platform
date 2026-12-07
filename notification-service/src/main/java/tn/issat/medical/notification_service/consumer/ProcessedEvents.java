package tn.issat.medical.notification_service.consumer;

import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Component
public class ProcessedEvents {

    private static final int DEFAULT_MAX_ENTRIES = 10_000;

    private final Map<UUID, Boolean> seen;

    public ProcessedEvents() {
        this(DEFAULT_MAX_ENTRIES);
    }

    public ProcessedEvents(int maxEntries) {
        this.seen = Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<UUID, Boolean> eldest) {
                return size() > maxEntries;
            }
        });
    }

    public boolean isProcessed(UUID eventId) {
        return seen.containsKey(eventId);
    }

    public void markProcessed(UUID eventId) {
        seen.put(eventId, Boolean.TRUE);
    }
}
