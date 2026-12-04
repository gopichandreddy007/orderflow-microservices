package dev.gopichand.orderflow.inventory.domain;

import dev.gopichand.orderflow.inventory.event.InventoryResultEvent;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Remembers each order's outcome so a redelivered Kafka message never reserves stock twice. */
@Entity
@Table(name = "processed_orders")
public class ProcessedOrder {

    @Id
    @Column(name = "order_id")
    private UUID orderId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 16)
    private InventoryResultEvent.Status status;

    @Column(name = "total_amount", precision = 12, scale = 2)
    private BigDecimal totalAmount;

    @Column(length = 255)
    private String reason;

    @Column(name = "processed_at", nullable = false)
    private Instant processedAt;

    protected ProcessedOrder() {}

    public static ProcessedOrder of(InventoryResultEvent result) {
        ProcessedOrder p = new ProcessedOrder();
        p.orderId = result.orderId();
        p.status = result.status();
        p.totalAmount = result.totalAmount();
        p.reason = result.reason();
        p.processedAt = Instant.now();
        return p;
    }

    public InventoryResultEvent toEvent() {
        return new InventoryResultEvent(orderId, status, totalAmount, reason);
    }

    public UUID getOrderId() { return orderId; }
}
