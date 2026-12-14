package com.chargecheck.api.ingest;

/**
 * Response returned when an ingest event is accepted (or recognized as a duplicate).
 */
public record IngestEventResponse(
        String eventId,
        boolean accepted,
        boolean duplicate) {
}
