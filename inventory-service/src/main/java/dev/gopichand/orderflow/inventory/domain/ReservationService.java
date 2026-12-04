package dev.gopichand.orderflow.inventory.domain;

import dev.gopichand.orderflow.inventory.event.InventoryResultEvent;
import dev.gopichand.orderflow.inventory.event.OrderCreatedEvent;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReservationService {

    private static final Logger log = LoggerFactory.getLogger(ReservationService.class);

    private final ProductRepository products;
    private final ProcessedOrderRepository processed;
    private final ApplicationEventPublisher events;

    public ReservationService(ProductRepository products, ProcessedOrderRepository processed,
                              ApplicationEventPublisher events) {
        this.products = products;
        this.processed = processed;
        this.events = events;
    }

    /**
     * Reserves stock for every line of the order, or for none of them. The result is recorded
     * and raised as an event, which is sent to Kafka after the transaction commits. A repeated
     * order id re-sends the recorded result instead of reserving again (idempotent consumer).
     */
    @Transactional
    public InventoryResultEvent reserve(OrderCreatedEvent order) {
        var previous = processed.findById(order.orderId());
        if (previous.isPresent()) {
            log.info("Order {} was already processed; re-sending its result", order.orderId());
            InventoryResultEvent result = previous.get().toEvent();
            events.publishEvent(result);
            return result;
        }

        InventoryResultEvent result = decide(order);
        processed.save(ProcessedOrder.of(result));
        events.publishEvent(result);
        log.info("Order {} -> {}{}", order.orderId(), result.status(),
                result.reason() == null ? "" : " (" + result.reason() + ")");
        return result;
    }

    private InventoryResultEvent decide(OrderCreatedEvent order) {
        if (order.lines() == null || order.lines().isEmpty()) {
            return InventoryResultEvent.rejected(order.orderId(), "Order has no lines");
        }
        List<String> skus = order.lines().stream().map(OrderCreatedEvent.Line::sku).toList();
        Map<String, Product> bySku = products.lockAllBySku(skus).stream()
                .collect(Collectors.toMap(Product::getSku, Function.identity()));

        // Check every line first so a rejection leaves all stock untouched.
        for (OrderCreatedEvent.Line line : order.lines()) {
            Product product = bySku.get(line.sku());
            if (product == null) {
                return InventoryResultEvent.rejected(order.orderId(), "Unknown SKU " + line.sku());
            }
            if (!product.canReserve(line.quantity())) {
                return InventoryResultEvent.rejected(order.orderId(), "Insufficient stock for %s (requested %d, available %d)"
                        .formatted(line.sku(), line.quantity(), product.getAvailableQuantity()));
            }
        }

        BigDecimal total = BigDecimal.ZERO;
        for (OrderCreatedEvent.Line line : order.lines()) {
            Product product = bySku.get(line.sku());
            product.reserve(line.quantity());
            total = total.add(product.getPrice().multiply(BigDecimal.valueOf(line.quantity())));
        }
        return InventoryResultEvent.reserved(order.orderId(), total);
    }
}
