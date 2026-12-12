package com.chargecheck.simulator;

import java.time.Instant;
import java.util.UUID;

/**
 * Immutable charger telemetry event using OCPP 1.6 status names.
 */
public record ChargerEvent(
        UUID eventId,
        String chargerId,
        String eventType,
        long seqNum,
        String status,
        Instant occurredAt) {

    public String toJson() {
        return "{\"eventId\":\"" + eventId
                + "\",\"chargerId\":\"" + escape(chargerId)
                + "\",\"eventType\":\"" + escape(eventType)
                + "\",\"seqNum\":" + seqNum
                + ",\"status\":\"" + escape(status)
                + "\",\"occurredAt\":\"" + occurredAt
                + "\"}";
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
