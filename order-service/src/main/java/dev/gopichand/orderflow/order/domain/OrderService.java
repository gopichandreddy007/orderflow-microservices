package dev.gopichand.orderflow.order.domain;

import dev.gopichand.orderflow.order.api.CreateOrderRequest;
import dev.gopichand.orderflow.order.api.OrderResponse;
import dev.gopichand.orderflow.order.api.PageResponse;
import dev.gopichand.orderflow.order.event.InventoryResultEvent;
import dev.gopichand.orderflow.order.event.OrderCreatedEvent;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orders;
    private final ApplicationEventPublisher events;

    public OrderService(OrderRepository orders, ApplicationEventPublisher events) {
        this.orders = orders;
        this.events = events;
    }

    /**
     * Saves the order as PENDING and raises an OrderCreatedEvent. The event is sent to Kafka
     * only after the transaction commits, so consumers never see an order that was rolled back.
     */
    @Transactional
    public OrderResponse placeOrder(String customerId, CreateOrderRequest request) {
        Map<String, Integer> merged = new LinkedHashMap<>();
        request.lines().forEach(l -> merged.merge(l.sku().trim().toUpperCase(), l.quantity(), Integer::sum));
        List<OrderLine> lines = merged.entrySet().stream()
                .map(e -> new OrderLine(e.getKey(), e.getValue()))
                .toList();

        Order order = orders.save(Order.place(customerId, lines));
        events.publishEvent(new OrderCreatedEvent(
                order.getId(),
                customerId,
                lines.stream().map(l -> new OrderCreatedEvent.Line(l.getSku(), l.getQuantity())).toList(),
                order.getCreatedAt()));
        log.info("Order {} placed by {} with {} line(s)", order.getId(), customerId, lines.size());
        return OrderResponse.from(order);
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrder(UUID id, Requester requester) {
        Order order = orders.findById(id)
                .filter(o -> requester.admin() || o.getCustomerId().equals(requester.username()))
                .orElseThrow(() -> new OrderNotFoundException(id)); // 404, not 403: don't reveal other customers' ids
        return OrderResponse.from(order);
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> listOrders(Requester requester, Pageable pageable) {
        Page<Order> page = requester.admin()
                ? orders.findAll(pageable)
                : orders.findByCustomerId(requester.username(), pageable);
        return PageResponse.from(page.map(OrderResponse::from));
    }

    /** Applies the inventory decision. Safe to call more than once for the same order. */
    @Transactional
    public void applyInventoryResult(InventoryResultEvent result) {
        orders.findById(result.orderId()).ifPresentOrElse(order -> {
            boolean changed = result.status() == InventoryResultEvent.Status.RESERVED
                    ? order.confirm(result.totalAmount())
                    : order.reject(result.reason());
            if (changed) {
                log.info("Order {} is now {}", order.getId(), order.getStatus());
            } else {
                log.info("Ignoring duplicate inventory result for order {} ({})", order.getId(), order.getStatus());
            }
        }, () -> log.warn("Inventory result for unknown order {}", result.orderId()));
    }
}
