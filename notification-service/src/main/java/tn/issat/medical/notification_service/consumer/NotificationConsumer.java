package tn.issat.medical.notification_service.consumer;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import reactor.core.Disposable;
import reactor.core.publisher.Mono;
import reactor.rabbitmq.AcknowledgableDelivery;
import reactor.rabbitmq.ConsumeOptions;
import reactor.rabbitmq.Receiver;
import reactor.util.retry.Retry;
import tn.issat.medical.notification_service.config.RabbitConfig;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
public class NotificationConsumer {

    private static final Logger log = LoggerFactory.getLogger(NotificationConsumer.class);

    private final TopologyDeclarer declarer;
    private final Receiver receiver;
    private final NotificationHandler handler;
    private final AtomicBoolean started = new AtomicBoolean(false);
    private volatile Disposable subscription;

    public NotificationConsumer(
            TopologyDeclarer declarer,
            Receiver receiver,
            NotificationHandler handler
    ) {
        this.declarer = declarer;
        this.receiver = receiver;
        this.handler = handler;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void startConsuming() {
        if (!started.compareAndSet(false, true)) {
            log.warn("Consumer already started; ignoring duplicate start request");
            return;
        }
        this.subscription = declarer.declare()
                .doOnSuccess(v -> log.info("RabbitMQ topology declared; subscribing to {}", RabbitConfig.QUEUE_NAME))
                .thenMany(receiver.consumeManualAck(RabbitConfig.QUEUE_NAME, new ConsumeOptions().qos(10)))
                .concatMap(this::processDelivery)
                .retryWhen(Retry.backoff(Long.MAX_VALUE, Duration.ofSeconds(2))
                        .maxBackoff(Duration.ofSeconds(30))
                        .doBeforeRetry(signal -> log.warn(
                                "RabbitMQ consumer stream disconnected (attempt {}), reconnecting...",
                                signal.totalRetries() + 1
                        )))
                .subscribe();
    }

    Mono<Void> processDelivery(AcknowledgableDelivery delivery) {
        return handler.handle(delivery.getBody())
                .then(Mono.fromRunnable(delivery::ack))
                .onErrorResume(ex -> {
                    String routingKey = delivery.getEnvelope() != null
                            ? delivery.getEnvelope().getRoutingKey()
                            : "unknown";
                    log.error(
                            "Rejecting message to DLQ: routingKey={}, exceptionClass={}",
                            routingKey,
                            ex.getClass().getSimpleName()
                    );
                    return Mono.fromRunnable(() -> delivery.nack(false));
                })
                .then();
    }

    @PreDestroy
    public void stopConsuming() {
        Disposable current = subscription;
        if (current != null && !current.isDisposed()) {
            current.dispose();
        }
        started.set(false);
    }
}