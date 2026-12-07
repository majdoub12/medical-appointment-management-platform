package tn.issat.medical.notification_service.mail;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

@Component
public class ReactiveMailSender {

    private final JavaMailSender javaMailSender;
    private final String fromAddress;

    public ReactiveMailSender(
            JavaMailSender javaMailSender,
            @Value("${notification.mail.from}") String fromAddress
    ) {
        this.javaMailSender = javaMailSender;
        this.fromAddress = fromAddress;
    }

    public Mono<Void> send(EmailMessage message) {
        return Mono.fromCallable(() -> buildMimeMessage(message))
                .flatMap(mimeMessage -> Mono.fromRunnable(() -> javaMailSender.send(mimeMessage))
                        .subscribeOn(Schedulers.boundedElastic())
                        .timeout(Duration.ofSeconds(10)))
                .then();
    }

    private MimeMessage buildMimeMessage(EmailMessage message) throws MessagingException {
        MimeMessage mimeMessage = javaMailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, false, StandardCharsets.UTF_8.name());
        helper.setFrom(fromAddress);
        helper.setTo(message.to());
        helper.setSubject(message.subject());
        helper.setText(message.body(), false);
        return mimeMessage;
    }
}
