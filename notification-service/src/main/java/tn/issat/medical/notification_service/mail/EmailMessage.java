package tn.issat.medical.notification_service.mail;

public record EmailMessage(
        String to,
        String subject,
        String body
) {
}
