package dev.gopichand.orderflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gopichand.orderflow.inventory.domain.ProductRepository;
import dev.gopichand.orderflow.inventory.domain.ReservationService;
import dev.gopichand.orderflow.inventory.event.InventoryResultEvent;
import dev.gopichand.orderflow.inventory.event.OrderCreatedEvent;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

/** Runs the real Flyway schema and seed data on H2; each test rolls back. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(ReservationService.class)
@RecordApplicationEvents
class ReservationServiceTest {

    @Autowired ReservationService reservations;
    @Autowired ProductRepository products;
    @Autowired ApplicationEvents events;

    @Test
    void reservesEveryLineAndTotalsThePrice() {
        InventoryResultEvent result = reservations.reserve(order(line("KB-001", 2), line("MS-002", 3)));

        assertThat(result.status()).isEqualTo(InventoryResultEvent.Status.RESERVED);
        assertThat(result.totalAmount()).isEqualByComparingTo("268.48"); // 2 x 89.99 + 3 x 29.50
        assertThat(stock("KB-001")).isEqualTo(48);
        assertThat(stock("MS-002")).isEqualTo(117);
        assertThat(events.stream(InventoryResultEvent.class)).containsExactly(result);
    }

    @Test
    void rejectsTheWholeOrderWhenOneLineIsShort() {
        InventoryResultEvent result = reservations.reserve(order(line("KB-001", 1), line("MN-003", 16)));

        assertThat(result.status()).isEqualTo(InventoryResultEvent.Status.REJECTED);
        assertThat(result.reason()).isEqualTo("Insufficient stock for MN-003 (requested 16, available 15)");
        assertThat(stock("KB-001")).isEqualTo(50); // untouched: all or nothing
        assertThat(stock("MN-003")).isEqualTo(15);
    }

    @Test
    void rejectsUnknownSkus() {
        InventoryResultEvent result = reservations.reserve(order(line("NOPE-1", 1)));

        assertThat(result.status()).isEqualTo(InventoryResultEvent.Status.REJECTED);
        assertThat(result.reason()).isEqualTo("Unknown SKU NOPE-1");
    }

    @Test
    void aRedeliveredOrderIsNotReservedTwice() {
        OrderCreatedEvent order = order(line("HD-004", 5));

        InventoryResultEvent first = reservations.reserve(order);
        InventoryResultEvent second = reservations.reserve(order);

        assertThat(second).isEqualTo(first);
        assertThat(stock("HD-004")).isEqualTo(25);
        assertThat(events.stream(InventoryResultEvent.class)).hasSize(2); // result is re-sent, stock is not touched
    }

    private int stock(String sku) {
        return products.findBySku(sku).orElseThrow().getAvailableQuantity();
    }

    private static OrderCreatedEvent.Line line(String sku, int qty) {
        return new OrderCreatedEvent.Line(sku, qty);
    }

    private static OrderCreatedEvent order(OrderCreatedEvent.Line... lines) {
        return new OrderCreatedEvent(UUID.randomUUID(), "alice", List.of(lines), Instant.now());
    }
}
