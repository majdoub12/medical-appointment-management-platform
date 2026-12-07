package tn.issat.medical.rendez_vous_service.integration;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.cloud.contract.stubrunner.spring.AutoConfigureStubRunner;
import org.springframework.cloud.contract.stubrunner.spring.StubRunnerProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import tn.issat.medical.rendez_vous_service.repository.AppointmentRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "jwt.secret=dGVzdC1zZWNyZXQta2V5LXRoYXQtaXMtYXQtbGVhc3QtMzItYnl0ZXM=",
                "internal.api-key=test-key",
                "eureka.client.enabled=false",
                "calendrier.use-load-balancer=false",
                "calendrier.base-url=http://localhost:8095",
                "booking.release-retry-delay-ms=0"
        }
)
@AutoConfigureMockMvc
@AutoConfigureStubRunner(
        ids = "tn.issat.medical:calendrier-service:+:stubs:8095",
        stubsMode = StubRunnerProperties.StubsMode.LOCAL
)
@Import(AbstractIntegrationTest.RabbitTestTopologyConfig.class)
public abstract class AbstractIntegrationTest {

    public static final String TEST_EVENTS_QUEUE = "test.events";

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    static final RabbitMQContainer RABBITMQ = new RabbitMQContainer("rabbitmq:3.13-management-alpine");

    static {
        POSTGRES.start();
        RABBITMQ.start();
    }

    @DynamicPropertySource
    static void registerRabbitProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.rabbitmq.host", RABBITMQ::getHost);
        registry.add("spring.rabbitmq.port", RABBITMQ::getAmqpPort);
        registry.add("spring.rabbitmq.username", RABBITMQ::getAdminUsername);
        registry.add("spring.rabbitmq.password", RABBITMQ::getAdminPassword);
    }

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected AppointmentRepository appointmentRepository;

    @Autowired
    protected RabbitAdmin rabbitAdmin;

    @Autowired
    protected RabbitTemplate rabbitTemplate;

    @Autowired
    protected TopicExchange appointmentExchange;

    @Autowired
    protected Queue testEventsQueue;

    @Autowired
    protected Binding testEventsBinding;

    @Autowired
    protected JsonMapper jsonMapper;

    @BeforeEach
    void resetState() {
        rabbitAdmin.declareExchange(appointmentExchange);
        rabbitAdmin.declareQueue(testEventsQueue);
        rabbitAdmin.declareBinding(testEventsBinding);
        appointmentRepository.deleteAll();
        while (rabbitTemplate.receive(TEST_EVENTS_QUEUE, 50) != null) {
            // Drain any leftover messages
        }
    }

    protected JwtRequestPostProcessor patientJwt(UUID patientId, String email, String name) {
        return jwt()
                .jwt(builder -> builder
                        .subject(patientId.toString())
                        .claim("email", email)
                        .claim("name", name)
                        .claim("role", "PATIENT"))
                .authorities(new SimpleGrantedAuthority("ROLE_PATIENT"));
    }

    protected JwtRequestPostProcessor doctorJwt(UUID doctorId, String email, String name) {
        return jwt()
                .jwt(builder -> builder
                        .subject(doctorId.toString())
                        .claim("email", email)
                        .claim("name", name)
                        .claim("role", "MEDECIN"))
                .authorities(new SimpleGrantedAuthority("ROLE_MEDECIN"));
    }

    protected JsonNode receiveEventJson(long timeoutMs) {
        Message message = rabbitTemplate.receive(TEST_EVENTS_QUEUE, timeoutMs);
        if (message == null) {
            return null;
        }
        String raw = new String(message.getBody(), StandardCharsets.UTF_8);
        return jsonMapper.readTree(raw);
    }

    @TestConfiguration
    static class RabbitTestTopologyConfig {

        @Bean
        public Queue testEventsQueue() {
            return new Queue(TEST_EVENTS_QUEUE, false, false, false);
        }

        @Bean
        public Binding testEventsBinding(Queue testEventsQueue, TopicExchange appointmentExchange) {
            return BindingBuilder.bind(testEventsQueue)
                    .to(appointmentExchange)
                    .with("appointment.*");
        }
    }
}
