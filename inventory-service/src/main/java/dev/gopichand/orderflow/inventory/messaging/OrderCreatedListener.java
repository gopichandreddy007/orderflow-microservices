package dev.gopichand.orderflow.inventory.messaging;

import dev.gopichand.orderflow.inventory.domain.ReservationService;
import dev.gopichand.orderflow.inventory.event.OrderCreatedEvent;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class OrderCreatedListener {

    private final ReservationService reservationService;

    public OrderCreatedListener(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @KafkaListener(topics = "${orderflow.topics.orders-created}")
    public void onOrderCreated(OrderCreatedEvent event) {
        reservationService.reserve(event);
    }
}
