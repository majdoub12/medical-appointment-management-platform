package tn.issat.medical.notification_service.consumer;

import com.rabbitmq.client.Envelope;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.rabbitmq.AcknowledgableDelivery;
import reactor.test.StepVerifier;

import java.nio.charset.StandardCharsets;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationConsumerTest {

    @Mock
    private TopologyDeclarer declarer;

    @Mock
    private reactor.rabbitmq.Receiver receiver;

    @Mock
    private NotificationHandler handler;

    @Mock
    private AcknowledgableDelivery delivery;

    private NotificationConsumer consumer;

    @BeforeEach
    void setUp() {
        consumer = new NotificationConsumer(declarer, receiver, handler);
        lenient().when(delivery.getBody()).thenReturn("{\"test\":1}".getBytes(StandardCharsets.UTF_8));
        lenient().when(delivery.getEnvelope()).thenReturn(new Envelope(1L, false, "appointment.exchange", "appointment.created"));
    }

    @Test
    void processDelivery_whenHandlerSucceeds_acksStrictlyAfterHandlerCompletesAndNeverNacks() {
        when(handler.handle(any())).thenReturn(Mono.empty());

        StepVerifier.create(consumer.processDelivery(delivery))
                .verifyComplete();

        InOrder inOrder = inOrder(handler, delivery);
        inOrder.verify(handler).handle(any());
        inOrder.verify(delivery).ack();
        verify(delivery, never()).nack(anyBoolean());
    }

    @Test
    void processDelivery_whenHandlerFails_nacksWithoutRequeueAndNeverAcks() {
        when(handler.handle(any())).thenReturn(Mono.error(new RuntimeException("Delivery failed")));

        StepVerifier.create(consumer.processDelivery(delivery))
                .verifyComplete();

        verify(delivery, times(1)).nack(false);
        verify(delivery, never()).ack();
    }
}
