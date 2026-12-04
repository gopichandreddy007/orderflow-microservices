package dev.gopichand.orderflow.order.event;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Published to the orders.created topic after an order is committed. */
public record OrderCreatedEvent(UUID orderId, String customerId, List<Line> lines, Instant createdAt) {

    public record Line(String sku, int quantity) {}
}
