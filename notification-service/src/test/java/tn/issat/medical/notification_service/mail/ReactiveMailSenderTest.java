package tn.issat.medical.notification_service.mail;

import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import reactor.test.StepVerifier;

import java.util.Properties;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReactiveMailSenderTest {

    @Mock
    private JavaMailSender javaMailSender;

    private ReactiveMailSender reactiveMailSender;

    @BeforeEach
    void setUp() {
        when(javaMailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage(Session.getInstance(new Properties())));
        reactiveMailSender = new ReactiveMailSender(javaMailSender, "no-reply@clinic.local");
    }

    @Test
    void send_deliversMessageOnBoundedElasticScheduler() throws Exception {
        AtomicReference<String> threadName = new AtomicReference<>();
        AtomicReference<String> capturedRecipient = new AtomicReference<>();

        doAnswer(inv -> {
            threadName.set(Thread.currentThread().getName());
            MimeMessage msg = inv.getArgument(0);
            capturedRecipient.set(msg.getRecipients(Message.RecipientType.TO)[0].toString());
            return null;
        }).when(javaMailSender).send(any(MimeMessage.class));

        EmailMessage email = new EmailMessage("patient@mail.tn", "Confirmation", "Bonjour Élodie");

        StepVerifier.create(reactiveMailSender.send(email))
                .verifyComplete();

        verify(javaMailSender, times(1)).send(any(MimeMessage.class));
        assertEquals("patient@mail.tn", capturedRecipient.get());
        assertNotNull(threadName.get());
        assertTrue(threadName.get().contains("boundedElastic"), "Expected boundedElastic thread, got: " + threadName.get());
    }

    @Test
    void send_whenJavaMailSenderThrows_emitsErrorSignal() {
        doThrow(new MailSendException("SMTP connection refused"))
                .when(javaMailSender).send(any(MimeMessage.class));

        EmailMessage email = new EmailMessage("patient@mail.tn", "Confirmation", "Bonjour");

        StepVerifier.create(reactiveMailSender.send(email))
                .expectError(MailSendException.class)
                .verify();
    }
}
