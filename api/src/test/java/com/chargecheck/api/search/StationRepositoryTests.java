package com.chargecheck.api.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.chargecheck.api.TestcontainersConfiguration;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@ActiveProfiles("seed")
class StationRepositoryTests {

    @Autowired
    private StationRepository stationRepository;

    @Autowired
    private DataSource dataSource;

    @Test
    void seedInsertsTenThousandStations() {
        assertThat(stationRepository.countStations()).isEqualTo(10_000L);
    }

    @Test
    void findNearbyOrdersByDistanceRespectsRadiusAndIsFast() {
        // Warm up query plan cache
        stationRepository.findNearby(12.9716, 77.5946, 5_000.0, 20);

        long startNanos = System.nanoTime();
        List<NearbyStation> nearby = stationRepository.findNearby(12.9716, 77.5946, 5_000.0, 20);
        long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;

        assertThat(nearby).isNotEmpty();
        assertThat(nearby.size()).isLessThanOrEqualTo(20);
        assertThat(elapsedMs).isLessThan(200L);

        double prevDistance = -1.0;
        for (NearbyStation station : nearby) {
            assertThat(station.distanceMeters()).isLessThanOrEqualTo(5_000.0);
            assertThat(station.distanceMeters()).isGreaterThanOrEqualTo(prevDistance);
            prevDistance = station.distanceMeters();
        }
    }

    @Test
    void findNearbyUsesSpatialIndexInExecutionPlan() throws Exception {
        String sql = """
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

        StringBuilder planXml = new StringBuilder();
        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute("SET STATISTICS XML ON");
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setDouble(1, 12.9716);
                ps.setDouble(2, 77.5946);
                ps.setInt(3, 20);
                ps.setDouble(4, 5_000.0);
                boolean hasResultSet = ps.execute();
                while (hasResultSet || ps.getUpdateCount() != -1) {
                    if (hasResultSet) {
                        try (ResultSet rs = ps.getResultSet()) {
                            if (rs.getMetaData().getColumnCount() == 1) {
                                while (rs.next()) {
                                    planXml.append(rs.getString(1));
                                }
                            } else {
                                while (rs.next()) {
                                    // Drain data rows before advancing to the XML Showplan result set
                                }
                            }
                        }
                    }
                    hasResultSet = ps.getMoreResults();
                }
            } finally {
                stmt.execute("SET STATISTICS XML OFF");
            }
        }

        String plan = planXml.toString();
        System.out.println("SPATIAL_EXECUTION_PLAN=" + plan);
        assertThat(plan).contains("IX_stations_location");
    }

    @Test
    void findNearbyRejectsInvalidInputs() {
        assertThatThrownBy(() -> stationRepository.findNearby(91.0, 77.5, 5_000.0, 10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> stationRepository.findNearby(12.9, 77.5, 0.0, 10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> stationRepository.findNearby(12.9, 77.5, 5_000.0, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
