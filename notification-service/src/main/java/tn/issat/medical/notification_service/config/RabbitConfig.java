package tn.issat.medical.notification_service.config;

import com.rabbitmq.client.ConnectionFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.scheduler.Schedulers;
import reactor.rabbitmq.RabbitFlux;
import reactor.rabbitmq.Receiver;
import reactor.rabbitmq.ReceiverOptions;
import reactor.rabbitmq.Sender;
import reactor.rabbitmq.SenderOptions;

@Configuration
public class RabbitConfig {

    public static final String EXCHANGE_NAME = "appointment.exchange";
    public static final String QUEUE_NAME = "notification.email";
    public static final String DLQ_NAME = "notification.email.dlq";
    public static final String BINDING_KEY = "appointment.*";

    @Bean
    public ConnectionFactory rabbitConnectionFactory(
            @Value("${notification.rabbit.host}") String host,
            @Value("${notification.rabbit.port}") int port,
            @Value("${notification.rabbit.username}") String username,
            @Value("${notification.rabbit.password}") String password
    ) {
        ConnectionFactory cf = new ConnectionFactory();
        cf.setHost(host);
        cf.setPort(port);
        cf.setUsername(username);
        cf.setPassword(password);
        cf.useNio();
        return cf;
    }

    @Bean(destroyMethod = "close")
    public Receiver rabbitReceiver(ConnectionFactory connectionFactory) {
        ReceiverOptions options = new ReceiverOptions()
                .connectionFactory(connectionFactory)
                .connectionSubscriptionScheduler(Schedulers.boundedElastic());
        return RabbitFlux.createReceiver(options);
    }

    @Bean(destroyMethod = "close")
    public Sender rabbitSender(ConnectionFactory connectionFactory) {
        SenderOptions options = new SenderOptions()
                .connectionFactory(connectionFactory)
                .resourceManagementScheduler(Schedulers.boundedElastic());
        return RabbitFlux.createSender(options);
    }
}
