package com.chargecheck.api.ingest;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for operator telemetry ingestion.
 */
@RestController
@RequestMapping("/api/v1/ingest")
public class IngestController {

    private final IngestService ingestService;

    public IngestController(IngestService ingestService) {
        this.ingestService = ingestService;
    }

    @PostMapping("/events")
    public ResponseEntity<IngestEventResponse> ingestEvent(
            @RequestHeader(value = "X-API-Key", required = false) String apiKey,
            @Valid @RequestBody IngestEventRequest request) {
        IngestEventResponse response = ingestService.ingest(apiKey, request);
        return ResponseEntity.accepted().body(response);
    }
}
