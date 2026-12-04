package dev.gopichand.orderflow.inventory.event;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Consumed from orders.created. Each service owns its own copy of the event contract,
 * so the services share a JSON schema rather than a Java library.
 */
public record OrderCreatedEvent(UUID orderId, String customerId, List<Line> lines, Instant createdAt) {

    public record Line(String sku, int quantity) {}
}
