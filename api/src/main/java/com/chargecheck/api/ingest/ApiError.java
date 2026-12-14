package com.chargecheck.api.ingest;

import java.time.Instant;
import java.util.Map;

/**
 * Standard error response body for ingestion endpoints.
 */
public record ApiError(
        int status,
        String error,
        String message,
        Map<String, String> fieldErrors,
        Instant timestamp) {
}
