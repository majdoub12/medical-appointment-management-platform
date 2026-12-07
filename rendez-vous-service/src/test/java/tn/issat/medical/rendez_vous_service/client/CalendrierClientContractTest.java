package tn.issat.medical.rendez_vous_service.client;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.contract.stubrunner.spring.AutoConfigureStubRunner;
import org.springframework.cloud.contract.stubrunner.spring.StubRunnerProperties;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import tn.issat.medical.rendez_vous_service.config.CalendrierClientConfig;
import tn.issat.medical.rendez_vous_service.exception.CalendrierUnavailableException;
import tn.issat.medical.rendez_vous_service.exception.SlotNotFoundException;
import tn.issat.medical.rendez_vous_service.exception.SlotUnavailableException;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(
        classes = {CalendrierClientConfig.class, CalendrierClient.class},
        properties = {
                "calendrier.base-url=http://localhost:8095",
                "calendrier.use-load-balancer=false",
                "internal.api-key=any-key-for-test",
                "eureka.client.enabled=false"
        }
)
@AutoConfigureStubRunner(
        ids = "tn.issat.medical:calendrier-service:+:stubs:8095",
        stubsMode = StubRunnerProperties.StubsMode.LOCAL
)
class CalendrierClientContractTest {

    private static final UUID AVAILABLE_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID DOCTOR_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final UUID BOOKED_ID = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
    private static final UUID UNKNOWN_ID = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");

    @Autowired
    private CalendrierClient calendrierClient;

    @Test
    void reserveAvailableSlot_returnsSnapshotMatchingContract() {
        SlotSnapshot snapshot = calendrierClient.reserve(AVAILABLE_ID);

        assertNotNull(snapshot);
        assertEquals(AVAILABLE_ID, snapshot.slotId());
        assertEquals(DOCTOR_ID, snapshot.doctorId());
        assertEquals("Dr Test", snapshot.doctorName());
        assertEquals(
                OffsetDateTime.parse("2026-12-20T09:00:00+01:00").toInstant(),
                snapshot.startTime().toInstant()
        );
        assertEquals(
                OffsetDateTime.parse("2026-12-20T09:30:00+01:00").toInstant(),
                snapshot.endTime().toInstant()
        );
    }

    @Test
    void reserveBookedSlot_throwsSlotUnavailableException() {
        assertThrows(SlotUnavailableException.class, () -> calendrierClient.reserve(BOOKED_ID));
    }

    @Test
    void reserveUnknownSlot_throwsSlotNotFoundException() {
        assertThrows(SlotNotFoundException.class, () -> calendrierClient.reserve(UNKNOWN_ID));
    }

    @Test
    void unreachableService_throwsCalendrierUnavailableExceptionQuickly() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(500));
        factory.setReadTimeout(Duration.ofMillis(500));

        RestClient closedPortClient = RestClient.builder()
                .baseUrl("http://localhost:1")
                .requestFactory(factory)
                .build();

        CalendrierClient offlineClient = new CalendrierClient(closedPortClient, "any-key");

        assertTimeoutPreemptively(Duration.ofSeconds(2), () ->
                assertThrows(CalendrierUnavailableException.class, () -> offlineClient.reserve(AVAILABLE_ID))
        );
    }
}
