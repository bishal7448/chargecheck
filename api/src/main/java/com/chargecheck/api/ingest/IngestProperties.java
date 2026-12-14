package com.chargecheck.api.ingest;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Externalized configuration for event ingestion, validation, rate limiting, and Kafka publishing.
 */
@ConfigurationProperties(prefix = "chargecheck.ingest")
public record IngestProperties(
        List<String> apiKeys,
        String topic,
        int topicPartitions,
        Duration dedupTtl,
        Duration maxFutureSkew,
        long rateLimitPerWindow,
        Duration rateLimitWindow,
        Duration kafkaSendTimeout,
        long retryAfterSeconds) {
}
