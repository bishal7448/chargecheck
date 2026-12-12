package com.chargecheck.api.search;

/**
 * Projection returned by nearby station spatial queries.
 */
public record NearbyStation(
        String id,
        String name,
        String city,
        String operatorName,
        double lat,
        double lng,
        double distanceMeters) {
}
