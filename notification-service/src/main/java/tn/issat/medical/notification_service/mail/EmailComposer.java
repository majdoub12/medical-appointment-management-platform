package tn.issat.medical.notification_service.mail;

import org.springframework.stereotype.Component;
import tn.issat.medical.notification_service.event.AppointmentEvent;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

@Component
public class EmailComposer {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");

    private final ZoneId clinicZone;

    public EmailComposer(ZoneId clinicZone) {
        this.clinicZone = clinicZone;
    }

    public EmailMessage compose(AppointmentEvent event) {
        return switch (event.eventType()) {
            case AppointmentEvent.TYPE_CREATED -> composeCreated(event);
            case AppointmentEvent.TYPE_CANCELLED -> composeCancelled(event);
            default -> throw new IllegalArgumentException("Unsupported eventType: " + event.eventType());
        };
    }

    private EmailMessage composeCreated(AppointmentEvent event) {
        String patientName = safeText(event.patientName(), "Patient(e)");
        String doctorName = safeText(event.doctorName(), "votre médecin");
        String date = safeText(event.appointmentDate(), "");
        String start = safeText(event.startTime(), "");
        String end = safeText(event.endTime(), "");

        String subject = sanitizeHeader("Confirmation de rendez-vous : " + date);

        String body = """
                Bonjour %s,

                Votre rendez-vous avec %s est confirmé :
                  Date : %s
                  Horaire : de %s à %s
                  Référence : %s

                Cordialement,
                Plateforme Médicale
                """.formatted(
                patientName,
                doctorName,
                date,
                start,
                end,
                event.appointmentId()
        );

        return new EmailMessage(event.patientEmail(), subject, body);
    }

    private EmailMessage composeCancelled(AppointmentEvent event) {
        String patientName = safeText(event.patientName(), "Patient(e)");
        String doctorName = safeText(event.doctorName(), "votre médecin");

        String cancelledDate = "";
        String cancelledTime = "";
        if (event.cancelledAt() != null) {
            ZonedDateTime localCancelled = event.cancelledAt().atZone(clinicZone);
            cancelledDate = localCancelled.format(DATE_FORMATTER);
            cancelledTime = localCancelled.format(TIME_FORMATTER);
        }

        String subject = sanitizeHeader("Annulation de rendez-vous : Réf. " + event.appointmentId());

        String body = """
                Bonjour %s,

                Votre rendez-vous avec %s a été annulé :
                  Référence : %s
                  Annulé le : %s à %s

                Cordialement,
                Plateforme Médicale
                """.formatted(
                patientName,
                doctorName,
                event.appointmentId(),
                cancelledDate,
                cancelledTime
        );

        return new EmailMessage(event.patientEmail(), subject, body);
    }

    private static String safeText(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value;
    }

    private static String sanitizeHeader(String header) {
        return header.replace("\r", "").replace("\n", "");
    }
}
