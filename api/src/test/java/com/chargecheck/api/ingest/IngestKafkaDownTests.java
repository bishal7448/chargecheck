package com.chargecheck.api.ingest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.chargecheck.api.TestcontainersConfiguration;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {
        "chargecheck.ingest.api-keys=test-key-kafka-down"
})
class IngestKafkaDownTests {

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private KafkaTemplate<String, String> kafkaTemplate;

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @BeforeEach
    void ensureTestChargerExists() {
        jdbcTemplate.update("""
                IF NOT EXISTS (SELECT 1 FROM stations WHERE id = 'stn-ingest-down')
                INSERT INTO stations (id, name, city, location, lat, lng)
                VALUES ('stn-ingest-down', 'Kafka Down Hub', 'Bengaluru', geography::Point(12.9716, 77.5946, 4326), 12.9716, 77.5946)
                """);
        jdbcTemplate.update("""
                IF NOT EXISTS (SELECT 1 FROM chargers WHERE id = 'chg-ingest-down')
                INSERT INTO chargers (id, station_id, connector_type, power_kw, status, confidence, last_event_seq)
                VALUES ('chg-ingest-down', 'stn-ingest-down', 'CCS2', 60.00, 'AVAILABLE', 0.900, 0)
                """);
    }

    @Test
    void kafkaUnavailableReturns503WithRetryAfter() throws Exception {
        CompletableFuture failed = new CompletableFuture<>();
        failed.completeExceptionally(new RuntimeException("Broker down"));
        when(kafkaTemplate.send(anyString(), anyString(), anyString())).thenReturn(failed);

        String body = """
                {
                  "eventId": "%s",
                  "chargerId": "chg-ingest-down",
                  "eventType": "STATUS_NOTIFICATION",
                  "seqNum": 1,
                  "status": "Available",
                  "occurredAt": "%s"
                }
                """.formatted(UUID.randomUUID(), Instant.now());

        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/api/v1/ingest/events"))
                .header("Content-Type", "application/json")
                .header("X-API-Key", "test-key-kafka-down")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(503);
        assertThat(response.headers().firstValue("Retry-After")).isPresent();
    }
}
