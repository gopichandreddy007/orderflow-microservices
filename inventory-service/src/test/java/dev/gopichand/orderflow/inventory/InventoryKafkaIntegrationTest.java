package dev.gopichand.orderflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gopichand.orderflow.inventory.domain.ProductRepository;
import dev.gopichand.orderflow.inventory.event.OrderCreatedEvent;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;

/** Sends OrderCreatedEvents through a real (embedded) broker and reads the results back. */
@SpringBootTest
@EmbeddedKafka(partitions = 1, topics = {"orders.created", "inventory.results"},
        bootstrapServersProperty = "spring.kafka.bootstrap-servers")
class InventoryKafkaIntegrationTest {

    @Autowired KafkaTemplate<String, Object> kafka;
    @Autowired EmbeddedKafkaBroker broker;
    @Autowired ProductRepository products;

    @Test
    void reservesStockAndPublishesTheResultExactlyOncePerOrder() {
        int before = products.findBySku("CB-005").orElseThrow().getAvailableQuantity();
        UUID orderId = UUID.randomUUID();
        OrderCreatedEvent order = new OrderCreatedEvent(orderId, "alice",
                List.of(new OrderCreatedEvent.Line("CB-005", 4)), Instant.now());

        kafka.send("orders.created", orderId.toString(), order);
        kafka.send("orders.created", orderId.toString(), order); // simulate redelivery

        List<ConsumerRecord<String, String>> results = awaitRecords("inventory.results", orderId, 2);
        assertThat(results).allSatisfy(r -> assertThat(r.value())
                .contains("\"status\":\"RESERVED\"", "\"totalAmount\":39.96"));
        assertThat(products.findBySku("CB-005").orElseThrow().getAvailableQuantity()).isEqualTo(before - 4);
    }

    private List<ConsumerRecord<String, String>> awaitRecords(String topic, UUID key, int count) {
        Map<String, Object> props = KafkaTestUtils.consumerProps("test-" + UUID.randomUUID(), "false", broker);
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        List<ConsumerRecord<String, String>> found = new ArrayList<>();
        try (Consumer<String, String> consumer = new DefaultKafkaConsumerFactory<String, String>(props).createConsumer()) {
            broker.consumeFromAnEmbeddedTopic(consumer, topic);
            long deadline = System.currentTimeMillis() + 20_000;
            while (found.size() < count && System.currentTimeMillis() < deadline) {
                KafkaTestUtils.getRecords(consumer, Duration.ofSeconds(2))
                        .forEach(r -> { if (key.toString().equals(r.key())) found.add(r); });
            }
        }
        assertThat(found).as("records on %s for %s", topic, key).hasSize(count);
        return found;
    }
}
