package tn.issat.medical.calendrier_service.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tn.issat.medical.calendrier_service.dto.SlotReleaseResponse;
import tn.issat.medical.calendrier_service.dto.SlotSnapshot;
import tn.issat.medical.calendrier_service.exception.SlotNotAvailableException;
import tn.issat.medical.calendrier_service.exception.SlotNotFoundException;
import tn.issat.medical.calendrier_service.model.AvailabilitySlot;
import tn.issat.medical.calendrier_service.model.SlotStatus;
import tn.issat.medical.calendrier_service.repository.SlotRepository;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers
@TestPropertySource(properties = {
        "jwt.secret=dGVzdC1zZWNyZXQta2V5LXRoYXQtaXMtYXQtbGVhc3QtMzItYnl0ZXM=",
        "internal.api-key=test-internal-key-for-integration-tests",
        "eureka.client.enabled=false"
})
class SlotReservationIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withInitScript("init-btree-gist.sql");

    @Autowired
    private SlotService slotService;

    @Autowired
    private SlotRepository slotRepository;

    @BeforeEach
    void cleanDb() {
        slotRepository.deleteAll();
    }

    @Test
    void concurrentReservation_allowsExactlyOneWinner() throws Exception {
        Instant start = Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MINUTES);
        AvailabilitySlot slot = slotRepository.saveAndFlush(new AvailabilitySlot(
                UUID.randomUUID(),
                "Dr Concurrent",
                start,
                start.plus(30, ChronoUnit.MINUTES),
                SlotStatus.AVAILABLE
        ));

        int threadCount = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch readyLatch = new CountDownLatch(threadCount);
        CountDownLatch startGun = new CountDownLatch(1);

        AtomicInteger successes = new AtomicInteger(0);
        AtomicInteger conflicts = new AtomicInteger(0);
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < threadCount; i++) {
            futures.add(executor.submit(() -> {
                readyLatch.countDown();
                startGun.await();
                try {
                    slotService.reserve(slot.getId());
                    successes.incrementAndGet();
                } catch (SlotNotAvailableException e) {
                    conflicts.incrementAndGet();
                }
                return null;
            }));
        }

        assertTrue(readyLatch.await(5, TimeUnit.SECONDS));
        startGun.countDown();

        for (Future<?> f : futures) {
            f.get(10, TimeUnit.SECONDS);
        }
        executor.shutdown();

        assertEquals(1, successes.get(), "Exactly 1 thread must win the reservation");
        assertEquals(9, conflicts.get(), "All other 9 threads must receive SlotNotAvailableException");

        AvailabilitySlot persisted = slotRepository.findById(slot.getId()).orElseThrow();
        assertEquals(SlotStatus.BOOKED, persisted.getStatus());
    }

    @Test
    void reserveReleaseLifecycle_andEdgeCases() {
        Instant futureStart = Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MINUTES);
        AvailabilitySlot futureSlot = slotRepository.saveAndFlush(new AvailabilitySlot(
                UUID.randomUUID(),
                "Dr Lifecycle",
                futureStart,
                futureStart.plus(30, ChronoUnit.MINUTES),
                SlotStatus.AVAILABLE
        ));

        UUID slotId = futureSlot.getId();

        // 1. Reserve succeeds
        SlotSnapshot snapshot = slotService.reserve(slotId);
        assertEquals(slotId, snapshot.slotId());

        // 2. Second reserve fails with 409
        assertThrows(SlotNotAvailableException.class, () -> slotService.reserve(slotId));

        // 3. Release succeeds, and second release is idempotent
        SlotReleaseResponse rel1 = slotService.release(slotId);
        SlotReleaseResponse rel2 = slotService.release(slotId);
        assertEquals(SlotStatus.AVAILABLE, rel1.status());
        assertEquals(SlotStatus.AVAILABLE, rel2.status());

        // 4. Reserve after release succeeds again
        SlotSnapshot rebooked = slotService.reserve(slotId);
        assertEquals(slotId, rebooked.slotId());

        // 5. Unknown UUID throws 404 on both reserve and release
        UUID unknown = UUID.randomUUID();
        assertThrows(SlotNotFoundException.class, () -> slotService.reserve(unknown));
        assertThrows(SlotNotFoundException.class, () -> slotService.release(unknown));

        // 6. Past slot cannot be reserved (409)
        Instant pastStart = Instant.now().minus(2, ChronoUnit.HOURS).truncatedTo(ChronoUnit.MINUTES);
        AvailabilitySlot pastSlot = slotRepository.saveAndFlush(new AvailabilitySlot(
                UUID.randomUUID(),
                "Dr Past",
                pastStart,
                pastStart.plus(30, ChronoUnit.MINUTES),
                SlotStatus.AVAILABLE
        ));
        assertThrows(SlotNotAvailableException.class, () -> slotService.reserve(pastSlot.getId()));
    }
}
