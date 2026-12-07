package tn.issat.medical.notification_service.consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import tn.issat.medical.notification_service.event.AppointmentEvent;
import tn.issat.medical.notification_service.mail.EmailComposer;
import tn.issat.medical.notification_service.mail.EmailMessage;
import tn.issat.medical.notification_service.mail.ReactiveMailSender;
import tools.jackson.databind.json.JsonMapper;

import java.util.Set;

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

    public NotificationHandler(
            JsonMapper jsonMapper,
            EmailComposer emailComposer,
            ReactiveMailSender mailSender
    ) {
        this.jsonMapper = jsonMapper;
        this.emailComposer = emailComposer;
        this.mailSender = mailSender;
    }

    public Mono<Void> handle(byte[] body) {
        return Mono.fromCallable(() -> parseAndValidate(body))
                .flatMap(event -> {
                    EmailMessage message = emailComposer.compose(event);
                    return mailSender.send(message)
                            .doOnSuccess(v -> log.info(
                                    "Notification email sent: eventType={}, appointmentId={}, eventId={}",
                                    event.eventType(),
                                    event.appointmentId(),
                                    event.eventId()
                            ));
                });
    }

    private AppointmentEvent parseAndValidate(byte[] body) {
        if (body == null || body.length == 0) {
            throw new IllegalArgumentException("Empty message payload");
        }

        AppointmentEvent event = jsonMapper.readValue(body, AppointmentEvent.class);

        if (event.eventId() == null) {
            throw new IllegalArgumentException("Missing eventId");
        }
        if (event.appointmentId() == null) {
            throw new IllegalArgumentException("Missing appointmentId");
        }
        if (event.patientEmail() == null || event.patientEmail().isBlank()) {
            throw new IllegalArgumentException("Missing patientEmail");
        }
        if (event.eventType() == null || !SUPPORTED_EVENT_TYPES.contains(event.eventType())) {
            throw new IllegalArgumentException("Unsupported or missing eventType: " + event.eventType());
        }

        return event;
    }
}
