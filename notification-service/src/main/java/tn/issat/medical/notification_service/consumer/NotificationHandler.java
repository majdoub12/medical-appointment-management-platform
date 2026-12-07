package tn.issat.medical.notification_service.consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailSendException;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;
import tn.issat.medical.notification_service.event.AppointmentEvent;
import tn.issat.medical.notification_service.exception.InvalidEventException;
import tn.issat.medical.notification_service.mail.EmailComposer;
import tn.issat.medical.notification_service.mail.EmailMessage;
import tn.issat.medical.notification_service.mail.ReactiveMailSender;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.Set;
import java.util.concurrent.TimeoutException;

@Component
public class NotificationHandler {

    private static final Logger log = LoggerFactory.getLogger(NotificationHandler.class);
    private static final Set<String> SUPPORTED_EVENT_TYPES = Set.of(
            AppointmentEvent.TYPE_CREATED,
            AppointmentEvent.TYPE_CANCELLED
    );

    private final JsonMapper jsonMapper;
    private final EmailComposer emailComposer;
    private final ReactiveMailSender mailSender;
    private final ProcessedEvents processedEvents;
    private final long maxRetries;
    private final long initialBackoffMs;

    public NotificationHandler(
            JsonMapper jsonMapper,
            EmailComposer emailComposer,
            ReactiveMailSender mailSender,
            ProcessedEvents processedEvents,
            @Value("${notification.retry.max-retries:3}") long maxRetries,
            @Value("${notification.retry.initial-backoff-ms:1000}") long initialBackoffMs
    ) {
        this.jsonMapper = jsonMapper;
        this.emailComposer = emailComposer;
        this.mailSender = mailSender;
        this.processedEvents = processedEvents;
        this.maxRetries = maxRetries;
        this.initialBackoffMs = initialBackoffMs;
    }

    public Mono<Void> handle(byte[] body) {
        return Mono.fromCallable(() -> parseAndValidate(body))
                .flatMap(event -> {
                    if (processedEvents.isProcessed(event.eventId())) {
                        log.info(
                                "Duplicate event ignored: eventId={}, eventType={}, appointmentId={}",
                                event.eventId(),
                                event.eventType(),
                                event.appointmentId()
                        );
                        return Mono.empty();
                    }

                    EmailMessage message = emailComposer.compose(event);

                    return mailSender.send(message)
                            .retryWhen(Retry.backoff(maxRetries, Duration.ofMillis(initialBackoffMs))
                                    .filter(NotificationHandler::isTransient)
                                    .doBeforeRetry(sig -> log.warn(
                                            "Retrying notification send: eventId={}, eventType={}, appointmentId={}, attempt={}, exceptionClass={}",
                                            event.eventId(),
                                            event.eventType(),
                                            event.appointmentId(),
                                            sig.totalRetries() + 1,
                                            sig.failure().getClass().getSimpleName()
                                    )))
                            .doOnSuccess(v -> {
                                processedEvents.markProcessed(event.eventId());
                                log.info(
                                        "Notification email sent: eventType={}, appointmentId={}, eventId={}",
                                        event.eventType(),
                                        event.appointmentId(),
                                        event.eventId()
                                );
                            })
                            .doOnError(ex -> log.error(
                                    "Notification delivery failed permanently: eventId={}, eventType={}, appointmentId={}, exceptionClass={}",
                                    event.eventId(),
                                    event.eventType(),
                                    event.appointmentId(),
                                    ex.getClass().getSimpleName()
                            ));
                });
    }

    private static boolean isTransient(Throwable ex) {
        return ex instanceof MailSendException || ex instanceof TimeoutException;
    }

    private AppointmentEvent parseAndValidate(byte[] body) {
        if (body == null || body.length == 0) {
            throw new InvalidEventException("Empty message payload");
        }

        AppointmentEvent event;
        try {
            event = jsonMapper.readValue(body, AppointmentEvent.class);
        } catch (Exception ex) {
            throw new InvalidEventException("Malformed JSON payload", ex);
        }

        if (event == null) {
            throw new InvalidEventException("Null event payload");
        }
        if (event.eventId() == null) {
            throw new InvalidEventException("Missing eventId");
        }
        if (event.appointmentId() == null) {
            throw new InvalidEventException("Missing appointmentId");
        }
        if (event.patientEmail() == null || event.patientEmail().isBlank()) {
            throw new InvalidEventException("Missing patientEmail");
        }
        if (event.eventType() == null || !SUPPORTED_EVENT_TYPES.contains(event.eventType())) {
            throw new InvalidEventException("Unsupported or missing eventType");
        }

        return event;
    }
}
