package com.chargecheck.api.search;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Parameterised JDBC repository for stations and spatial proximity search.
 */
@Repository
public class StationRepository {

    private static final String FIND_NEARBY_SQL = """
            DECLARE @origin GEOGRAPHY = geography::Point(?, ?, 4326);
            SELECT TOP (?)
                s.id,
                s.name,
                s.city,
                s.operator_name,
                s.lat,
                s.lng,
                s.location.STDistance(@origin) AS distance_meters
            FROM stations s
            WHERE s.location.STDistance(@origin) <= ?
            ORDER BY distance_meters ASC
            """;

    private final JdbcTemplate jdbcTemplate;

    public StationRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Finds up to {@code limit} stations within {@code radiusMeters} of (lat, lng), ordered nearest first.
     */
    public List<NearbyStation> findNearby(double lat, double lng, double radiusMeters, int limit) {
        validateCoordinates(lat, lng);
        if (radiusMeters <= 0) {
            throw new IllegalArgumentException("radiusMeters must be positive");
        }
        if (limit <= 0) {
            throw new IllegalArgumentException("limit must be positive");
        }

        return jdbcTemplate.query(
                FIND_NEARBY_SQL,
                (rs, rowNum) -> new NearbyStation(
                        rs.getString("id"),
                        rs.getString("name"),
                        rs.getString("city"),
                        rs.getString("operator_name"),
                        rs.getDouble("lat"),
                        rs.getDouble("lng"),
                        rs.getDouble("distance_meters")),
                lat, lng, limit, radiusMeters);
    }

    public long countStations() {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM stations", Long.class);
        return count == null ? 0L : count;
    }

    private static void validateCoordinates(double lat, double lng) {
        if (lat < -90.0 || lat > 90.0) {
            throw new IllegalArgumentException("lat must be between -90 and 90");
        }
        if (lng < -180.0 || lng > 180.0) {
            throw new IllegalArgumentException("lng must be between -180 and 180");
        }
    }
}
