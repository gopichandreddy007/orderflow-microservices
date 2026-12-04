package dev.gopichand.orderflow.order.messaging;

import dev.gopichand.orderflow.order.config.OrderFlowProperties;
import dev.gopichand.orderflow.order.event.OrderCreatedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class OrderEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(OrderEventPublisher.class);

    private final KafkaTemplate<String, Object> kafka;
    private final OrderFlowProperties props;

    public OrderEventPublisher(KafkaTemplate<String, Object> kafka, OrderFlowProperties props) {
        this.kafka = kafka;
        this.props = props;
    }

    /** Keyed by order id so every event for one order lands on the same partition, in order. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOrderCreated(OrderCreatedEvent event) {
        kafka.send(props.topics().ordersCreated(), event.orderId().toString(), event)
                .whenComplete((result, ex) -> {
                    if (ex != null) log.error("Failed to publish OrderCreatedEvent {}", event.orderId(), ex);
                    else log.debug("Published OrderCreatedEvent {} to {}", event.orderId(), result.getRecordMetadata());
                });
    }
}
