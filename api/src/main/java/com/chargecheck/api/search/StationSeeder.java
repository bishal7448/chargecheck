package com.chargecheck.api.search;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds stations and chargers clustered around 20 Indian cities using a deterministic random seed.
 */
@Service
public class StationSeeder {

    private static final int BATCH_SIZE = 1_000;
    public static final long DEFAULT_SEED = 42L;
    public static final int DEFAULT_STATION_COUNT = 10_000;

    private record CityCenter(String name, double lat, double lng) {
    }

    private static final List<CityCenter> CITIES = List.of(
            new CityCenter("Delhi", 28.6139, 77.2090),
            new CityCenter("Mumbai", 19.0760, 72.8777),
            new CityCenter("Bengaluru", 12.9716, 77.5946),
            new CityCenter("Hyderabad", 17.3850, 78.4867),
            new CityCenter("Chennai", 13.0827, 80.2707),
            new CityCenter("Kolkata", 22.5726, 88.3639),
            new CityCenter("Pune", 18.5204, 73.8567),
            new CityCenter("Ahmedabad", 23.0225, 72.5714),
            new CityCenter("Jaipur", 26.9124, 75.7873),
            new CityCenter("Surat", 21.1702, 72.8311),
            new CityCenter("Lucknow", 26.8467, 80.9462),
            new CityCenter("Kanpur", 26.4499, 80.3319),
            new CityCenter("Nagpur", 21.1458, 79.0882),
            new CityCenter("Indore", 22.7196, 75.8577),
            new CityCenter("Bhopal", 23.2599, 77.4126),
            new CityCenter("Patna", 25.5941, 85.1376),
            new CityCenter("Vadodara", 22.3072, 73.1812),
            new CityCenter("Kochi", 9.9312, 76.2673),
            new CityCenter("Chandigarh", 30.7333, 76.7794),
            new CityCenter("Coimbatore", 11.0168, 76.9558)
    );

    private static final String[] OPERATORS = {"Tata Power", "Statiq", "Ather Grid", "Jio-bp", "Zeon"};
    private static final String[] CONNECTORS = {"CCS2", "Type2", "CHAdeMO"};
    private static final BigDecimal[] POWERS = {
            new BigDecimal("22.00"), new BigDecimal("50.00"), new BigDecimal("60.00"), new BigDecimal("120.00")
    };
    private static final String[] STATUSES = {"AVAILABLE", "OCCUPIED", "AVAILABLE", "AVAILABLE", "FAULTED"};

    private static final String INSERT_STATION_SQL = """
            INSERT INTO stations (id, name, address, city, operator_name, location, lat, lng)
            VALUES (?, ?, ?, ?, ?, geography::Point(?, ?, 4326), ?, ?)
            """;

    private static final String INSERT_CHARGER_SQL = """
            INSERT INTO chargers (id, station_id, connector_type, power_kw, status, confidence, last_event_seq)
            VALUES (?, ?, ?, ?, ?, ?, 1)
            """;

    private final JdbcTemplate jdbcTemplate;
    private final StationRepository stationRepository;

    public StationSeeder(JdbcTemplate jdbcTemplate, StationRepository stationRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.stationRepository = stationRepository;
    }

    @Transactional
    public void seedIfEmpty(int stationCount, long randomSeed) {
        if (stationRepository.countStations() > 0) {
            return;
        }
        Random random = new Random(randomSeed);
        List<Object[]> stationBatch = new ArrayList<>(BATCH_SIZE);
        List<Object[]> chargerBatch = new ArrayList<>(BATCH_SIZE * 2);

        for (int i = 0; i < stationCount; i++) {
            CityCenter city = CITIES.get(i % CITIES.size());
            double lat = clamp(city.lat() + random.nextGaussian() * 0.08, -89.9, 89.9);
            double lng = clamp(city.lng() + random.nextGaussian() * 0.08, -179.9, 179.9);
            String stationId = "stn-" + String.format("%05d", i);
            String operator = OPERATORS[random.nextInt(OPERATORS.length)];

            stationBatch.add(new Object[]{
                    stationId,
                    operator + " " + city.name() + " Hub #" + (i + 1),
                    "Sector " + (1 + random.nextInt(50)) + ", " + city.name(),
                    city.name(),
                    operator,
                    lat,
                    lng,
                    lat,
                    lng
            });

            int chargerCount = 1 + random.nextInt(3);
            for (int c = 1; c <= chargerCount; c++) {
                chargerBatch.add(new Object[]{
                        stationId + "-c" + c,
                        stationId,
                        CONNECTORS[random.nextInt(CONNECTORS.length)],
                        POWERS[random.nextInt(POWERS.length)],
                        STATUSES[random.nextInt(STATUSES.length)],
                        new BigDecimal("0.900")
                });
            }

            if (stationBatch.size() >= BATCH_SIZE) {
                flushBatches(stationBatch, chargerBatch);
            }
        }
        flushBatches(stationBatch, chargerBatch);
    }

    private void flushBatches(List<Object[]> stationBatch, List<Object[]> chargerBatch) {
        if (!stationBatch.isEmpty()) {
            jdbcTemplate.batchUpdate(INSERT_STATION_SQL, stationBatch);
            stationBatch.clear();
        }
        if (!chargerBatch.isEmpty()) {
            jdbcTemplate.batchUpdate(INSERT_CHARGER_SQL, chargerBatch);
            chargerBatch.clear();
        }
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
