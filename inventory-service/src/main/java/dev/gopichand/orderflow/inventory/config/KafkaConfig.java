package dev.gopichand.orderflow.inventory.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class KafkaConfig {

    @Bean
    NewTopic ordersCreatedTopic(InventoryProperties props) {
        return TopicBuilder.name(props.topics().ordersCreated()).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic inventoryResultsTopic(InventoryProperties props) {
        return TopicBuilder.name(props.topics().inventoryResults()).partitions(3).replicas(1).build();
    }

    /** Retry a failed record twice, one second apart, then park it on "<topic>.DLT". */
    @Bean
    CommonErrorHandler kafkaErrorHandler(KafkaTemplate<Object, Object> template) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(template,
                (record, ex) -> new TopicPartition(record.topic() + ".DLT", -1));
        return new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, 2));
    }
}
