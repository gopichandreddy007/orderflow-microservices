package dev.gopichand.orderflow.order.event;

import java.math.BigDecimal;
import java.util.UUID;

/** Consumed from the inventory.results topic: whether stock was reserved for an order. */
public record InventoryResultEvent(UUID orderId, Status status, BigDecimal totalAmount, String reason) {

    public enum Status { RESERVED, REJECTED }
}
