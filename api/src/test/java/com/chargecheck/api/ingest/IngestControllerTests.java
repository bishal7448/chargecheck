package com.chargecheck.api.ingest;

import static org.assertj.core.api.Assertions.assertThat;

import com.chargecheck.api.TestcontainersConfiguration;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.kafka.KafkaContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {
        "chargecheck.ingest.api-keys=test-key-1,test-key-rl",
        "chargecheck.ingest.rate-limit-per-window=10"
})
class IngestControllerTests {

    private static final String TEST_STATION_ID = "stn-ingest-1";
    private static final String TEST_CHARGER_ID = "chg-ingest-1";

    @LocalServerPort
    private int port;

    @Autowired
    private KafkaContainer kafkaContainer;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @BeforeEach
    void ensureTestChargerExists() {
        jdbcTemplate.update("""
                IF NOT EXISTS (SELECT 1 FROM stations WHERE id = ?)
                INSERT INTO stations (id, name, city, location, lat, lng)
                VALUES (?, 'Ingest Test Hub', 'Bengaluru', geography::Point(12.9716, 77.5946, 4326), 12.9716, 77.5946)
                """, TEST_STATION_ID, TEST_STATION_ID);
        jdbcTemplate.update("""
                IF NOT EXISTS (SELECT 1 FROM chargers WHERE id = ?)
                INSERT INTO chargers (id, station_id, connector_type, power_kw, status, confidence, last_event_seq)
                VALUES (?, ?, 'CCS2', 60.00, 'AVAILABLE', 0.900, 0)
                """, TEST_CHARGER_ID, TEST_CHARGER_ID, TEST_STATION_ID);
    }

    @Test
    void validEventReturns202AndPublishesToKafkaWithChargerIdKey() throws Exception {
        String eventId = UUID.randomUUID().toString();
        String body = eventJson(eventId, TEST_CHARGER_ID, 1L, "Charging", Instant.now().toString());

        HttpResponse<String> response = postEvent("test-key-1", body);
        assertThat(response.statusCode()).isEqualTo(202);

        JsonNode json = objectMapper.readTree(response.body());
        assertThat(json.get("eventId").asString()).isEqualTo(eventId);
        assertThat(json.get("accepted").asBoolean()).isTrue();
        assertThat(json.get("duplicate").asBoolean()).isFalse();

        // Verify Kafka record on charger.status.raw with key = chargerId
        Map<String, Object> props = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafkaContainer.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "ingest-test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName(),
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        boolean found = false;
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(props)) {
            consumer.subscribe(Collections.singletonList("charger.status.raw"));
            long deadline = System.currentTimeMillis() + 10_000L;
            while (System.currentTimeMillis() < deadline && !found) {
                ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(250));
                for (ConsumerRecord<String, String> rec : records) {
                    if (TEST_CHARGER_ID.equals(rec.key()) && rec.value().contains(eventId)) {
                        found = true;
                        break;
                    }
                }
            }
        }
        assertThat(found).isTrue();
    }

    @Test
    void duplicateEventIdReturns202WithDuplicateTrue() throws Exception {
        String eventId = UUID.randomUUID().toString();
        String body = eventJson(eventId, TEST_CHARGER_ID, 2L, "Available", Instant.now().toString());

        HttpResponse<String> first = postEvent("test-key-1", body);
        assertThat(first.statusCode()).isEqualTo(202);
        assertThat(objectMapper.readTree(first.body()).get("duplicate").asBoolean()).isFalse();

        HttpResponse<String> second = postEvent("test-key-1", body);
        assertThat(second.statusCode()).isEqualTo(202);
        assertThat(objectMapper.readTree(second.body()).get("duplicate").asBoolean()).isTrue();
    }

    @Test
    void validationFailuresReturn400() throws Exception {
        // Invalid UUID
        assertThat(postEvent("test-key-1",
                eventJson("not-a-uuid", TEST_CHARGER_ID, 1L, "Available", Instant.now().toString())).statusCode())
                .isEqualTo(400);

        // Unknown chargerId
        assertThat(postEvent("test-key-1",
                eventJson(UUID.randomUUID().toString(), "chg-missing", 1L, "Available", Instant.now().toString())).statusCode())
                .isEqualTo(400);

        // Invalid OCPP 1.6 status
        assertThat(postEvent("test-key-1",
                eventJson(UUID.randomUUID().toString(), TEST_CHARGER_ID, 1L, "Broken", Instant.now().toString())).statusCode())
                .isEqualTo(400);

        // Negative sequence number
        assertThat(postEvent("test-key-1",
                eventJson(UUID.randomUUID().toString(), TEST_CHARGER_ID, -1L, "Available", Instant.now().toString())).statusCode())
                .isEqualTo(400);

        // occurredAt more than 5 minutes in the future
        assertThat(postEvent("test-key-1",
                eventJson(UUID.randomUUID().toString(), TEST_CHARGER_ID, 1L, "Available",
                        Instant.now().plus(Duration.ofMinutes(10)).toString())).statusCode())
                .isEqualTo(400);
    }

    @Test
    void missingOrWrongApiKeyReturns401() throws Exception {
        String body = eventJson(UUID.randomUUID().toString(), TEST_CHARGER_ID, 1L, "Available", Instant.now().toString());

        assertThat(postEvent(null, body).statusCode()).isEqualTo(401);
        assertThat(postEvent("wrong-key", body).statusCode()).isEqualTo(401);
    }

    @Test
    void rateLimitExceededReturns429() throws Exception {
        String body = eventJson(UUID.randomUUID().toString(), TEST_CHARGER_ID, 1L, "Available", Instant.now().toString());
        // test-key-rl has limit 10; 10 succeed and the 11th triggers 429
        for (int i = 0; i < 10; i++) {
            HttpResponse<String> res = postEvent("test-key-rl",
                    eventJson(UUID.randomUUID().toString(), TEST_CHARGER_ID, 10L + i, "Available", Instant.now().toString()));
            assertThat(res.statusCode()).isEqualTo(202);
        }
        HttpResponse<String> limited = postEvent("test-key-rl", body);
        assertThat(limited.statusCode()).isEqualTo(429);
        assertThat(limited.headers().firstValue("Retry-After")).isPresent();
    }

    private HttpResponse<String> postEvent(String apiKey, String jsonBody) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/ingest/events"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody));
        if (apiKey != null) {
            builder.header("X-API-Key", apiKey);
        }
        return httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String eventJson(String eventId, String chargerId, long seqNum, String status, String occurredAt) {
        return """
                {
                  "eventId": "%s",
                  "chargerId": "%s",
                  "eventType": "STATUS_NOTIFICATION",
                  "seqNum": %d,
                  "status": "%s",
                  "occurredAt": "%s"
                }
                """.formatted(eventId, chargerId, seqNum, status, occurredAt);
    }
}
