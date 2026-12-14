package com.chargecheck.api.ingest;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Ensures the raw charger status Kafka topic exists with the configured partition count.
 */
@Configuration
public class KafkaTopicConfig {

    @Bean
    NewTopic chargerStatusRawTopic(IngestProperties properties) {
        return TopicBuilder.name(properties.topic())
                .partitions(properties.topicPartitions())
                .replicas(1)
                .build();
    }
}
