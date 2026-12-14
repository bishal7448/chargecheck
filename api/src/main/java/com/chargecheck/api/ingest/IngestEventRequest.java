package com.chargecheck.api.ingest;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.Instant;

/**
 * Inbound operator charger telemetry event payload.
 */
public record IngestEventRequest(
        @NotBlank(message = "eventId is required")
        @Pattern(
                regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
                message = "eventId must be a valid UUID")
        String eventId,

        @NotBlank(message = "chargerId is required")
        String chargerId,

        String eventType,

        @NotNull(message = "seqNum is required")
        @Min(value = 0, message = "seqNum must not be negative")
        Long seqNum,

        @NotBlank(message = "status is required")
        String status,

        @NotNull(message = "occurredAt is required")
        Instant occurredAt) {
}
