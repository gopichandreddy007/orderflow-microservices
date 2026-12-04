package dev.gopichand.orderflow.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.gopichand.orderflow.order.api.CreateOrderRequest;
import dev.gopichand.orderflow.order.api.OrderResponse;
import dev.gopichand.orderflow.order.domain.Order;
import dev.gopichand.orderflow.order.domain.OrderLine;
import dev.gopichand.orderflow.order.domain.OrderNotFoundException;
import dev.gopichand.orderflow.order.domain.OrderRepository;
import dev.gopichand.orderflow.order.domain.OrderService;
import dev.gopichand.orderflow.order.domain.OrderStatus;
import dev.gopichand.orderflow.order.domain.Requester;
import dev.gopichand.orderflow.order.event.InventoryResultEvent;
import dev.gopichand.orderflow.order.event.OrderCreatedEvent;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock OrderRepository orders;
    @Mock ApplicationEventPublisher events;

    @Test
    void placeOrderMergesDuplicateSkusAndRaisesEvent() {
        when(orders.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        OrderService service = new OrderService(orders, events);

        OrderResponse response = service.placeOrder("alice", new CreateOrderRequest(List.of(
                new CreateOrderRequest.Line("kb-001", 2),
                new CreateOrderRequest.Line(" KB-001 ", 1),
                new CreateOrderRequest.Line("MS-002", 4))));

        assertThat(response.status()).isEqualTo(OrderStatus.PENDING);
        assertThat(response.lines()).containsExactly(
                new OrderResponse.Line("KB-001", 3), new OrderResponse.Line("MS-002", 4));

        ArgumentCaptor<OrderCreatedEvent> event = ArgumentCaptor.forClass(OrderCreatedEvent.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().orderId()).isEqualTo(response.id());
        assertThat(event.getValue().customerId()).isEqualTo("alice");
        assertThat(event.getValue().lines()).hasSize(2);
    }

    @Test
    void customersCannotReadOtherCustomersOrders() {
        Order order = Order.place("alice", List.of(new OrderLine("KB-001", 1)));
        when(orders.findById(order.getId())).thenReturn(Optional.of(order));
        OrderService service = new OrderService(orders, events);

        assertThatThrownBy(() -> service.getOrder(order.getId(), new Requester("bob", false)))
                .isInstanceOf(OrderNotFoundException.class);
        assertThat(service.getOrder(order.getId(), new Requester("admin", true)).customerId()).isEqualTo("alice");
    }

    @Test
    void inventoryRejectionMarksOrderRejected() {
        Order order = Order.place("alice", List.of(new OrderLine("KB-001", 99)));
        when(orders.findById(order.getId())).thenReturn(Optional.of(order));
        OrderService service = new OrderService(orders, events);

        service.applyInventoryResult(new InventoryResultEvent(order.getId(),
                InventoryResultEvent.Status.REJECTED, null, "Insufficient stock"));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.REJECTED);
        assertThat(order.getRejectionReason()).isEqualTo("Insufficient stock");
    }

    @Test
    void inventoryReservationConfirmsOrderWithTotal() {
        Order order = Order.place("alice", List.of(new OrderLine("KB-001", 2)));
        when(orders.findById(order.getId())).thenReturn(Optional.of(order));
        OrderService service = new OrderService(orders, events);

        service.applyInventoryResult(new InventoryResultEvent(order.getId(),
                InventoryResultEvent.Status.RESERVED, new BigDecimal("179.98"), null));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(order.getTotalAmount()).isEqualByComparingTo("179.98");
    }
}
