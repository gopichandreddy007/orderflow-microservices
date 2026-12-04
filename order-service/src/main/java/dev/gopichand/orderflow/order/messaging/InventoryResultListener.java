package dev.gopichand.orderflow.order.messaging;

import dev.gopichand.orderflow.order.domain.OrderService;
import dev.gopichand.orderflow.order.event.InventoryResultEvent;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class InventoryResultListener {

    private final OrderService orderService;

    public InventoryResultListener(OrderService orderService) {
        this.orderService = orderService;
    }

    @KafkaListener(topics = "${orderflow.topics.inventory-results}")
    public void onInventoryResult(InventoryResultEvent event) {
        orderService.applyInventoryResult(event);
    }
}
