package com.chargecheck.simulator;

import java.util.List;

/**
 * CLI entrypoint for the ChargeCheck charger traffic simulator.
 */
public class SimulatorApp {

    public static void main(String[] args) throws Exception {
        SimulatorConfig config = SimulatorConfig.parse(args);
        List<ChargerEvent> events = new EventGenerator(config).generate();

        if (config.dryRun()) {
            for (ChargerEvent event : events) {
                System.out.println(event.toJson());
            }
            return;
        }

        EventSender sender = new EventSender(config.target());
        long intervalNanos = Math.max(1L, Math.round(1_000_000_000.0 / config.rate()));
        long nextSendNanos = System.nanoTime();

        for (ChargerEvent event : events) {
            long now = System.nanoTime();
            if (nextSendNanos > now) {
                long sleepMillis = (nextSendNanos - now) / 1_000_000L;
                int sleepNanos = (int) ((nextSendNanos - now) % 1_000_000L);
                Thread.sleep(sleepMillis, sleepNanos);
            }
            sender.send(event);
            nextSendNanos += intervalNanos;
        }
    }
}
