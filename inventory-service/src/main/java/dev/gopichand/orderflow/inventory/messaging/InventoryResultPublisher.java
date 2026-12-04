package dev.gopichand.orderflow.inventory.messaging;

import dev.gopichand.orderflow.inventory.config.InventoryProperties;
import dev.gopichand.orderflow.inventory.event.InventoryResultEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class InventoryResultPublisher {

    private static final Logger log = LoggerFactory.getLogger(InventoryResultPublisher.class);

    private final KafkaTemplate<String, Object> kafka;
    private final InventoryProperties props;

    public InventoryResultPublisher(KafkaTemplate<String, Object> kafka, InventoryProperties props) {
        this.kafka = kafka;
        this.props = props;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onResult(InventoryResultEvent result) {
        kafka.send(props.topics().inventoryResults(), result.orderId().toString(), result)
                .whenComplete((r, ex) -> {
                    if (ex != null) log.error("Failed to publish inventory result for {}", result.orderId(), ex);
                });
    }
}
