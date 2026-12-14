package com.chargecheck.api.ingest;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Parameterised JDBC lookup for validating charger existence.
 */
@Repository
public class ChargerLookupRepository {

    private static final String EXISTS_SQL = "SELECT TOP 1 1 FROM chargers WHERE id = ?";

    private final JdbcTemplate jdbcTemplate;

    public ChargerLookupRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean existsById(String chargerId) {
        List<Integer> rows = jdbcTemplate.query(EXISTS_SQL, (rs, rowNum) -> rs.getInt(1), chargerId);
        return !rows.isEmpty();
    }
}
