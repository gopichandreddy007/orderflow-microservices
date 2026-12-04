package dev.gopichand.orderflow.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import dev.gopichand.orderflow.order.event.InventoryResultEvent;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.web.servlet.MockMvc;

/** Full flow against a real (embedded) Kafka broker, with real JWTs issued by /api/auth/token. */
@SpringBootTest
@AutoConfigureMockMvc
@EmbeddedKafka(partitions = 1, topics = {"orders.created", "inventory.results"},
        bootstrapServersProperty = "spring.kafka.bootstrap-servers")
class OrderFlowIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired EmbeddedKafkaBroker broker;
    @Autowired KafkaTemplate<String, Object> kafka;

    @Test
    void orderIsConfirmedOnceInventoryReservesStock() throws Exception {
        String alice = token("alice", "customer123");
        UUID id = placeOrder(alice, "{\"lines\":[{\"sku\":\"kb-001\",\"quantity\":2},{\"sku\":\"KB-001\",\"quantity\":1}]}");

        ConsumerRecord<String, String> event = awaitRecord("orders.created", id);
        assertThat(event.value()).contains("\"customerId\":\"alice\"", "\"sku\":\"KB-001\"", "\"quantity\":3");

        kafka.send("inventory.results", id.toString(),
                new InventoryResultEvent(id, InventoryResultEvent.Status.RESERVED, new BigDecimal("269.97"), null));

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                mvc.perform(get("/api/orders/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + alice))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.status").value("CONFIRMED"))
                        .andExpect(jsonPath("$.totalAmount").value(269.97)));
    }

    @Test
    void orderIsRejectedWhenInventoryCannotReserve() throws Exception {
        String alice = token("alice", "customer123");
        UUID id = placeOrder(alice, "{\"lines\":[{\"sku\":\"MN-003\",\"quantity\":500}]}");

        kafka.send("inventory.results", id.toString(),
                new InventoryResultEvent(id, InventoryResultEvent.Status.REJECTED, null, "Insufficient stock for MN-003"));

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                mvc.perform(get("/api/orders/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + alice))
                        .andExpect(jsonPath("$.status").value("REJECTED"))
                        .andExpect(jsonPath("$.rejectionReason").value("Insufficient stock for MN-003")));
    }

    @Test
    void customersOnlySeeTheirOwnOrdersButAdminsSeeAll() throws Exception {
        UUID id = placeOrder(token("alice", "customer123"), "{\"lines\":[{\"sku\":\"MS-002\",\"quantity\":1}]}");

        mvc.perform(get("/api/orders/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + token("bob", "customer123")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/orders/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + token("admin", "admin123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customerId").value("alice"));
    }

    @Test
    void wrongPasswordIsRejected() throws Exception {
        mvc.perform(post("/api/auth/token").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"alice\",\"password\":\"nope\"}"))
                .andExpect(status().isUnauthorized());
    }

    private String token(String username, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/token").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    private UUID placeOrder(String token, String json) throws Exception {
        String body = mvc.perform(post("/api/orders").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.id"));
    }

    private ConsumerRecord<String, String> awaitRecord(String topic, UUID key) {
        Map<String, Object> props = KafkaTestUtils.consumerProps("test-" + UUID.randomUUID(), "false", broker);
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        try (Consumer<String, String> consumer = new DefaultKafkaConsumerFactory<String, String>(props).createConsumer()) {
            broker.consumeFromAnEmbeddedTopic(consumer, topic);
            long deadline = System.currentTimeMillis() + 15_000;
            while (System.currentTimeMillis() < deadline) {
                for (ConsumerRecord<String, String> r : KafkaTestUtils.getRecords(consumer, Duration.ofSeconds(2))) {
                    if (key.toString().equals(r.key())) return r;
                }
            }
        }
        throw new AssertionError("No record with key " + key + " on " + topic);
    }
}
