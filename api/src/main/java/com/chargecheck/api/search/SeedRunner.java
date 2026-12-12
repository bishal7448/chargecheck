package com.chargecheck.api.search;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Seeds 10,000 stations and their chargers when running with the "seed" Spring profile.
 */
@Component
@Profile("seed")
public class SeedRunner implements CommandLineRunner {

    private final StationSeeder stationSeeder;

    public SeedRunner(StationSeeder stationSeeder) {
        this.stationSeeder = stationSeeder;
    }

    @Override
    public void run(String... args) {
        stationSeeder.seedIfEmpty(StationSeeder.DEFAULT_STATION_COUNT, StationSeeder.DEFAULT_SEED);
    }
}
