package com.chargecheck.api.ingest;

import org.springframework.http.HttpStatus;

/**
 * Domain exception carrying an HTTP status code and optional Retry-After header value.
 */
public class IngestException extends RuntimeException {

    private final HttpStatus status;
    private final Long retryAfterSeconds;

    public IngestException(HttpStatus status, String message) {
        this(status, message, null, null);
    }

    public IngestException(HttpStatus status, String message, Long retryAfterSeconds, Throwable cause) {
        super(message, cause);
        this.status = status;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public HttpStatus status() {
        return status;
    }

    public Long retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
