package tn.issat.medical.notification_service.consumer;

import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.rabbitmq.BindingSpecification;
import reactor.rabbitmq.ExchangeSpecification;
import reactor.rabbitmq.QueueSpecification;
import reactor.rabbitmq.Sender;
import tn.issat.medical.notification_service.config.RabbitConfig;

import java.util.Map;

@Component
public class TopologyDeclarer {

    private final Sender sender;

    public TopologyDeclarer(Sender sender) {
        this.sender = sender;
    }

    public Mono<Void> declare() {
        ExchangeSpecification exchangeSpec = ExchangeSpecification.exchange(RabbitConfig.EXCHANGE_NAME)
                .type("topic")
                .durable(true);

        QueueSpecification dlqSpec = QueueSpecification.queue(RabbitConfig.DLQ_NAME)
                .durable(true);

        QueueSpecification mainQueueSpec = QueueSpecification.queue(RabbitConfig.QUEUE_NAME)
                .durable(true)
                .arguments(Map.of(
                        "x-dead-letter-exchange", "",
                        "x-dead-letter-routing-key", RabbitConfig.DLQ_NAME
                ));

        BindingSpecification bindingSpec = BindingSpecification.binding(
                RabbitConfig.EXCHANGE_NAME,
                RabbitConfig.BINDING_KEY,
                RabbitConfig.QUEUE_NAME
        );

        return sender.declareExchange(exchangeSpec)
                .then(sender.declareQueue(dlqSpec))
                .then(sender.declareQueue(mainQueueSpec))
                .then(sender.bind(bindingSpec))
                .then();
    }
}
