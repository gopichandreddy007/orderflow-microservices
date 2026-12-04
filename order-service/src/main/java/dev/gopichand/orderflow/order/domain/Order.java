package dev.gopichand.orderflow.order.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "orders")
public class Order {

    @Id
    private UUID id;

    @Column(name = "customer_id", nullable = false, length = 64)
    private String customerId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 16)
    private OrderStatus status;

    @Column(name = "total_amount", precision = 12, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "rejection_reason", length = 255)
    private String rejectionReason;

    @ElementCollection
    @BatchSize(size = 50)
    @CollectionTable(name = "order_lines", joinColumns = @JoinColumn(name = "order_id"))
    private List<OrderLine> lines = new ArrayList<>();

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    protected Order() {}

    public static Order place(String customerId, List<OrderLine> lines) {
        Order order = new Order();
        order.id = UUID.randomUUID();
        order.customerId = customerId;
        order.status = OrderStatus.PENDING;
        order.lines = new ArrayList<>(lines);
        order.createdAt = Instant.now();
        order.updatedAt = order.createdAt;
        return order;
    }

    /** Returns false if the order already left PENDING, so duplicate events are ignored. */
    public boolean confirm(BigDecimal total) {
        if (status != OrderStatus.PENDING) return false;
        status = OrderStatus.CONFIRMED;
        totalAmount = total;
        updatedAt = Instant.now();
        return true;
    }

    /** Returns false if the order already left PENDING, so duplicate events are ignored. */
    public boolean reject(String reason) {
        if (status != OrderStatus.PENDING) return false;
        status = OrderStatus.REJECTED;
        rejectionReason = reason;
        updatedAt = Instant.now();
        return true;
    }

    public UUID getId() { return id; }
    public String getCustomerId() { return customerId; }
    public OrderStatus getStatus() { return status; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public String getRejectionReason() { return rejectionReason; }
    public List<OrderLine> getLines() { return List.copyOf(lines); }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
