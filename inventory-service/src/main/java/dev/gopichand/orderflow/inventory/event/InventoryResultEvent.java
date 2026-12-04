package dev.gopichand.orderflow.inventory.event;

import java.math.BigDecimal;
import java.util.UUID;

/** Published to inventory.results once an order's stock is reserved or rejected. */
public record InventoryResultEvent(UUID orderId, Status status, BigDecimal totalAmount, String reason) {

    public enum Status { RESERVED, REJECTED }

    public static InventoryResultEvent reserved(UUID orderId, BigDecimal total) {
        return new InventoryResultEvent(orderId, Status.RESERVED, total, null);
    }

    public static InventoryResultEvent rejected(UUID orderId, String reason) {
        return new InventoryResultEvent(orderId, Status.REJECTED, null, reason);
    }
}
