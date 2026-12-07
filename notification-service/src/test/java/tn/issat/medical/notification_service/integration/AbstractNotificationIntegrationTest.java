package tn.issat.medical.notification_service.integration;

import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import com.rabbitmq.client.GetResponse;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.DockerImageName;
import tn.issat.medical.notification_service.config.RabbitConfig;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.awaitility.Awaitility.await;

/**
 * All integration tests share ONE Spring context (no @DirtiesContext anywhere),
 * so there is exactly one consumer on the queue.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "eureka.client.enabled=false",
                "clinic.zone-id=Africa/Tunis",
                "notification.retry.initial-backoff-ms=10",
                "notification.retry.max-retries=2",
                "spring.mail.properties.mail.smtp.connectiontimeout=3000",
                "spring.mail.properties.mail.smtp.timeout=3000",
                "spring.mail.properties.mail.smtp.writetimeout=3000"
        }
)
public abstract class AbstractNotificationIntegrationTest {

    static final RabbitMQContainer RABBITMQ = new RabbitMQContainer("rabbitmq:3.13-management-alpine");

    static final GenericContainer<?> MAILPIT = new GenericContainer<>(DockerImageName.parse("axllent/mailpit:v1.21"))
            .withExposedPorts(1025, 8025)
            .waitingFor(Wait.forHttp("/livez").forPort(8025));

    static {
        RABBITMQ.start();
        MAILPIT.start();
    }

    @DynamicPropertySource
    static void registerBaseProperties(DynamicPropertyRegistry registry) {
        registry.add("notification.rabbit.host", RABBITMQ::getHost);
        registry.add("notification.rabbit.port", RABBITMQ::getAmqpPort);
        registry.add("notification.rabbit.username", RABBITMQ::getAdminUsername);
        registry.add("notification.rabbit.password", RABBITMQ::getAdminPassword);
        registry.add("spring.mail.host", MAILPIT::getHost);
        registry.add("spring.mail.port", () -> MAILPIT.getMappedPort(1025));
    }

    @Autowired
    protected JsonMapper jsonMapper;

    protected final HttpClient httpClient = HttpClient.newHttpClient();

    @BeforeEach
    void prepareBrokerAndMailbox() throws Exception {
        // Exactly ONE consumer. If this stays at 2, an older Spring context is still running.
        await().atMost(Duration.ofSeconds(30))
                .pollInterval(Duration.ofMillis(200))
                .ignoreExceptions()
                .alias("exactly ONE consumer on " + RabbitConfig.QUEUE_NAME
                        + " (if it stays at 2, an older Spring context is still consuming)")
                .until(() -> consumerCount() == 1L);

        try (Connection conn = newConnection(); Channel ch = conn.createChannel()) {
            ch.queuePurge(RabbitConfig.QUEUE_NAME);
            ch.queuePurge(RabbitConfig.DLQ_NAME);
        }
        clearMailpit();
    }

    // ---------- RabbitMQ helpers ----------

    protected Connection newConnection() throws Exception {
        ConnectionFactory cf = new ConnectionFactory();
        cf.setHost(RABBITMQ.getHost());
        cf.setPort(RABBITMQ.getAmqpPort());
        cf.setUsername(RABBITMQ.getAdminUsername());
        cf.setPassword(RABBITMQ.getAdminPassword());
        return cf.newConnection();
    }

    protected long consumerCount() throws Exception {
        try (Connection conn = newConnection(); Channel ch = conn.createChannel()) {
            return ch.consumerCount(RabbitConfig.QUEUE_NAME);
        }
    }

    protected void publish(String routingKey, String json) throws Exception {
        try (Connection conn = newConnection(); Channel ch = conn.createChannel()) {
            AMQP.BasicProperties props = new AMQP.BasicProperties.Builder()
                    .contentType("application/json")
                    .deliveryMode(2)
                    .build();
            ch.basicPublish(
                    RabbitConfig.EXCHANGE_NAME,
                    routingKey,
                    props,
                    json.getBytes(StandardCharsets.UTF_8)
            );
        }
    }

    /** Removes and returns everything currently in the DLQ (destructive read). */
    protected List<String> drainDlq() throws Exception {
        List<String> bodies = new ArrayList<>();
        try (Connection conn = newConnection(); Channel ch = conn.createChannel()) {
            GetResponse response;
            while ((response = ch.basicGet(RabbitConfig.DLQ_NAME, true)) != null) {
                bodies.add(new String(response.getBody(), StandardCharsets.UTF_8));
            }
        }
        return bodies;
    }

    /** Waits until at least {@code expected} DLQ messages contain {@code marker}. */
    protected void awaitDlqMessagesContaining(String marker, int expected) {
        List<String> seen = new ArrayList<>();
        await().atMost(Duration.ofSeconds(20))
                .pollInterval(Duration.ofMillis(200))
                .ignoreExceptions()
                .alias(expected + " DLQ message(s) containing " + marker)
                .until(() -> {
                    seen.addAll(drainDlq());
                    return seen.stream().filter(body -> body.contains(marker)).count() >= expected;
                });
    }

    // ---------- Mailpit helpers ----------

    protected String mailpitBaseUrl() {
        return "http://" + MAILPIT.getHost() + ":" + MAILPIT.getMappedPort(8025);
    }

    protected void clearMailpit() throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(mailpitBaseUrl() + "/api/v1/messages"))
                .DELETE()
                .build();
        httpClient.send(req, HttpResponse.BodyHandlers.discarding());
    }

    protected JsonNode mailpitMessages() throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(mailpitBaseUrl() + "/api/v1/messages?limit=200"))
                .GET()
                .build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        JsonNode root = jsonMapper.readTree(resp.body());
        JsonNode messages = root.get("messages");
        return (messages != null && messages.isArray()) ? messages : jsonMapper.createArrayNode();
    }

    /** All emails addressed to exactly this recipient. */
    protected List<JsonNode> mailsTo(String address) throws Exception {
        List<JsonNode> result = new ArrayList<>();
        for (JsonNode message : mailpitMessages()) {
            JsonNode recipients = message.get("To");
            if (recipients == null || !recipients.isArray()) {
                continue;
            }
            for (JsonNode recipient : recipients) {
                if (address.equalsIgnoreCase(recipient.get("Address").asText())) {
                    result.add(message);
                    break;
                }
            }
        }
        return result;
    }

    /** Waits for the first email to {@code address} and returns its summary. */
    protected JsonNode awaitMailTo(String address) {
        AtomicReference<JsonNode> found = new AtomicReference<>();
        await().atMost(Duration.ofSeconds(20))
                .pollInterval(Duration.ofMillis(200))
                .ignoreExceptions()
                .alias("an email addressed to " + address)
                .until(() -> {
                    List<JsonNode> matches = mailsTo(address);
                    if (matches.isEmpty()) {
                        return false;
                    }
                    found.set(matches.get(0));
                    return true;
                });
        return found.get();
    }

    protected String mailpitMessageText(String messageId) throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(mailpitBaseUrl() + "/api/v1/message/" + messageId))
                .GET()
                .build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        JsonNode root = jsonMapper.readTree(resp.body());
        return root.get("Text").asText();
    }

    // ---------- Event builder ----------

    protected String eventJson(
            UUID eventId,
            String eventType,
            UUID appointmentId,
            String patientName,
            String patientEmail,
            String doctorName,
            String appointmentDate,
            String startTime,
            String endTime,
            String cancelledAtIso
    ) {
        String cancelledJson = (cancelledAtIso == null) ? "null" : "\"" + cancelledAtIso + "\"";
        return """
                {
                  "schemaVersion": 1,
                  "eventId": "%s",
                  "eventType": "%s",
                  "appointmentId": "%s",
                  "patientId": "%s",
                  "patientName": "%s",
                  "patientEmail": "%s",
                  "doctorId": "%s",
                  "doctorName": "%s",
                  "appointmentDate": "%s",
                  "startTime": "%s",
                  "endTime": "%s",
                  "cancelledAt": %s
                }
                """.formatted(
                eventId,
                eventType,
                appointmentId,
                UUID.randomUUID(),
                patientName,
                patientEmail,
                UUID.randomUUID(),
                doctorName,
                appointmentDate,
                startTime,
                endTime,
                cancelledJson
        );
    }
}