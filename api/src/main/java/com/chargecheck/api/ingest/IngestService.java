package com.chargecheck.api.ingest;

import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/**
 * Validates inbound charger events, deduplicates via Redis, and publishes to Kafka.
 */
@Service
public class IngestService {

    private final IngestProperties properties;
    private final IngestGuardService guardService;
    private final ChargerLookupRepository chargerLookupRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public IngestService(
            IngestProperties properties,
            IngestGuardService guardService,
            ChargerLookupRepository chargerLookupRepository,
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper) {
        this.properties = properties;
        this.guardService = guardService;
        this.chargerLookupRepository = chargerLookupRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.clock = Clock.systemUTC();
    }

    public IngestEventResponse ingest(String apiKey, IngestEventRequest request) {
        guardService.authenticate(apiKey);
        guardService.enforceRateLimit(apiKey);
        validateDomainRules(request);

        if (!guardService.claimEventId(request.eventId())) {
            return new IngestEventResponse(request.eventId(), true, true);
        }

        publishToKafka(request);
        return new IngestEventResponse(request.eventId(), true, false);
    }

    private void validateDomainRules(IngestEventRequest request) {
        if (!OcppStatus.isValid(request.status())) {
            throw new IngestException(
                    HttpStatus.BAD_REQUEST,
                    "status must be one of the OCPP 1.6 ChargePointStatus values");
        }
        Instant latestAllowed = Instant.now(clock).plus(properties.maxFutureSkew());
        if (request.occurredAt().isAfter(latestAllowed)) {
            throw new IngestException(
                    HttpStatus.BAD_REQUEST,
                    "occurredAt must not be more than " + properties.maxFutureSkew().toMinutes()
                            + " minutes in the future");
        }
        if (!chargerLookupRepository.existsById(request.chargerId())) {
            throw new IngestException(
                    HttpStatus.BAD_REQUEST,
                    "Unknown chargerId: " + request.chargerId());
        }
    }

    private void publishToKafka(IngestEventRequest request) {
        try {
            String payload = objectMapper.writeValueAsString(request);
            kafkaTemplate.send(properties.topic(), request.chargerId(), payload)
                    .get(properties.kafkaSendTimeout().toMillis(), TimeUnit.MILLISECONDS);
        } catch (Exception ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            guardService.releaseEventId(request.eventId());
            throw new IngestException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Kafka broker unavailable",
                    properties.retryAfterSeconds(),
                    ex);
        }
    }
}
