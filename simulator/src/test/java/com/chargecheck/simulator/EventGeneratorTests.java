package com.chargecheck.simulator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EventGeneratorTests {

    @Test
    void sameSeedProducesIdenticalEventsAndIds() {
        SimulatorConfig config = SimulatorConfig.parse(new String[]{
                "--chargers", "25",
                "--rate", "50",
                "--count", "500",
                "--duplicates", "10",
                "--out-of-order", "10",
                "--dropped", "5",
                "--faults", "5",
                "--seed", "42",
                "--dry-run"
        });

        List<ChargerEvent> run1 = new EventGenerator(config).generate();
        List<ChargerEvent> run2 = new EventGenerator(config).generate();

        assertEquals(500, run1.size());
        assertEquals(run1, run2);
        for (int i = 0; i < run1.size(); i++) {
            assertEquals(run1.get(i).toJson(), run2.get(i).toJson());
        }
    }

    @Test
    void duplicateShareMatchesConfiguredPercentage() {
        int total = 2_000;
        SimulatorConfig config = new SimulatorConfig(
                50, 100.0, total, 20.0, 0.0, 0.0, 5.0, 42L, "http://localhost:8080/api/v1/ingest/events", true);

        List<ChargerEvent> events = new EventGenerator(config).generate();
        Set<UUID> seenIds = new HashSet<>();
        int duplicates = 0;
        for (ChargerEvent event : events) {
            if (!seenIds.add(event.eventId())) {
                duplicates++;
            }
        }

        double actualPct = (duplicates * 100.0) / total;
        assertTrue(actualPct >= 16.0 && actualPct <= 24.0,
                "Expected ~20% duplicates, got " + actualPct + "%");
    }

    @Test
    void outOfOrderShareMatchesConfiguredPercentage() {
        int total = 2_000;
        SimulatorConfig config = new SimulatorConfig(
                20, 100.0, total, 0.0, 20.0, 0.0, 5.0, 42L, "http://localhost:8080/api/v1/ingest/events", true);

        List<ChargerEvent> events = new EventGenerator(config).generate();
        Map<String, Long> maxSeqByCharger = new HashMap<>();
        int outOfOrder = 0;
        for (ChargerEvent event : events) {
            long maxSeq = maxSeqByCharger.getOrDefault(event.chargerId(), 0L);
            if (event.seqNum() < maxSeq) {
                outOfOrder++;
            } else {
                maxSeqByCharger.put(event.chargerId(), event.seqNum());
            }
        }

        double actualPct = (outOfOrder * 100.0) / total;
        assertTrue(actualPct >= 15.0 && actualPct <= 25.0,
                "Expected ~20% out-of-order events, got " + actualPct + "%");
    }

    @Test
    void invalidCliArgumentsAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> SimulatorConfig.parse(new String[]{"--chargers", "0"}));
        assertThrows(IllegalArgumentException.class,
                () -> SimulatorConfig.parse(new String[]{"--duplicates", "105"}));
        assertThrows(IllegalArgumentException.class,
                () -> SimulatorConfig.parse(new String[]{"--unknown-flag"}));
    }
}
