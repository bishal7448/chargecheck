package com.chargecheck.simulator;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.UUID;

/**
 * Deterministic generator for charger heartbeats and OCPP 1.6 status notifications.
 */
public class EventGenerator {

    private static final Instant BASE_INSTANT = Instant.parse("2026-01-01T00:00:00Z");

    private static final String[] NORMAL_STATUSES = {
            "Available",
            "Preparing",
            "Charging",
            "SuspendedEVSE",
            "SuspendedEV",
            "Finishing",
            "Reserved",
            "Unavailable"
    };

    private record DelayedEvent(int releaseStep, ChargerEvent event) {
    }

    private final SimulatorConfig config;

    public EventGenerator(SimulatorConfig config) {
        this.config = config;
    }

    public List<ChargerEvent> generate() {
        Random random = new Random(config.seed());
        long[] nextSeq = new long[config.chargers()];
        String[] currentStatus = new String[config.chargers()];
        for (int i = 0; i < config.chargers(); i++) {
            nextSeq[i] = 1L;
            currentStatus[i] = "Available";
        }

        PriorityQueue<DelayedEvent> delayedQueue = new PriorityQueue<>(
                Comparator.comparingInt(DelayedEvent::releaseStep));
        List<ChargerEvent> emitted = new ArrayList<>(config.count());
        long stepMillis = Math.max(1L, Math.round(1000.0 / config.rate()));

        for (int i = 0; i < config.count(); i++) {
            Instant occurredAt = BASE_INSTANT.plusMillis(i * stepMillis);

            if (!delayedQueue.isEmpty() && delayedQueue.peek().releaseStep() <= i) {
                emitted.add(delayedQueue.poll().event());
                continue;
            }

            if (!emitted.isEmpty() && random.nextDouble() * 100.0 < config.duplicatesPct()) {
                ChargerEvent original = emitted.get(random.nextInt(emitted.size()));
                emitted.add(original);
                continue;
            }

            int chargerIdx = random.nextInt(config.chargers());

            // Simulate dropped events by advancing the sequence number without emitting
            while (random.nextDouble() * 100.0 < config.droppedPct()) {
                nextSeq[chargerIdx]++;
            }

            long seq = nextSeq[chargerIdx]++;
            ChargerEvent event = buildEvent(chargerIdx, seq, occurredAt, currentStatus, random);

            if (random.nextDouble() * 100.0 < config.outOfOrderPct() && i + 1 < config.count()) {
                // Hold the older event briefly and emit the next sequence number first
                int releaseStep = Math.min(config.count() - 1, i + 1 + random.nextInt(4));
                delayedQueue.add(new DelayedEvent(releaseStep, event));
                long newerSeq = nextSeq[chargerIdx]++;
                emitted.add(buildEvent(chargerIdx, newerSeq, occurredAt, currentStatus, random));
            } else {
                emitted.add(event);
            }
        }

        return emitted;
    }

    private ChargerEvent buildEvent(
            int chargerIdx,
            long seq,
            Instant occurredAt,
            String[] currentStatus,
            Random random) {
        String chargerId = String.format("chg-%04d", chargerIdx + 1);
        boolean isHeartbeat = random.nextDouble() < 0.35;
        String eventType = isHeartbeat ? "HEARTBEAT" : "STATUS_NOTIFICATION";
        String status;
        if (isHeartbeat) {
            status = currentStatus[chargerIdx];
        } else {
            if (random.nextDouble() * 100.0 < config.faultsPct()) {
                status = "Faulted";
            } else {
                status = NORMAL_STATUSES[random.nextInt(NORMAL_STATUSES.length)];
            }
            currentStatus[chargerIdx] = status;
        }

        String name = config.seed() + ":" + chargerId + ":" + seq;
        UUID eventId = UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
        return new ChargerEvent(eventId, chargerId, eventType, seq, status, occurredAt);
    }
}
