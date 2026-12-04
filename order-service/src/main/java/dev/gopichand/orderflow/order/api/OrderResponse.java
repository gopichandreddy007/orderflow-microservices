package dev.gopichand.orderflow.order.api;

import dev.gopichand.orderflow.order.domain.Order;
import dev.gopichand.orderflow.order.domain.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderResponse(
        UUID id,
        String customerId,
        OrderStatus status,
        List<Line> lines,
        BigDecimal totalAmount,
        String rejectionReason,
        Instant createdAt,
        Instant updatedAt) {

    public record Line(String sku, int quantity) {}

    public static OrderResponse from(Order o) {
        return new OrderResponse(
                o.getId(),
                o.getCustomerId(),
                o.getStatus(),
                o.getLines().stream().map(l -> new Line(l.getSku(), l.getQuantity())).toList(),
                o.getTotalAmount(),
                o.getRejectionReason(),
                o.getCreatedAt(),
                o.getUpdatedAt());
    }
}
