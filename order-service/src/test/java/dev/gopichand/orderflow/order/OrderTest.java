package dev.gopichand.orderflow.order;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gopichand.orderflow.order.domain.Order;
import dev.gopichand.orderflow.order.domain.OrderLine;
import dev.gopichand.orderflow.order.domain.OrderStatus;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class OrderTest {

    private final Order order = Order.place("alice", List.of(new OrderLine("KB-001", 1)));

    @Test
    void newOrderIsPending() {
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING);
        assertThat(order.getId()).isNotNull();
        assertThat(order.getTotalAmount()).isNull();
    }

    @Test
    void confirmSetsTotalOnlyOnce() {
        assertThat(order.confirm(new BigDecimal("89.99"))).isTrue();
        assertThat(order.confirm(new BigDecimal("1.00"))).isFalse();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(order.getTotalAmount()).isEqualByComparingTo("89.99");
    }

    @Test
    void aConfirmedOrderCannotBeRejectedLater() {
        order.confirm(new BigDecimal("89.99"));
        assertThat(order.reject("late duplicate")).isFalse();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(order.getRejectionReason()).isNull();
    }

    @Test
    void rejectKeepsTheReason() {
        assertThat(order.reject("Insufficient stock")).isTrue();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.REJECTED);
        assertThat(order.getRejectionReason()).isEqualTo("Insufficient stock");
    }
}
