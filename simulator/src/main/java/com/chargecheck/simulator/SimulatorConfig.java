package com.chargecheck.simulator;

/**
 * Validated configuration parsed from CLI arguments.
 */
public record SimulatorConfig(
        int chargers,
        double rate,
        int count,
        double duplicatesPct,
        double outOfOrderPct,
        double droppedPct,
        double faultsPct,
        long seed,
        String target,
        boolean dryRun) {

    public SimulatorConfig {
        if (chargers <= 0) {
            throw new IllegalArgumentException("--chargers must be positive");
        }
        if (rate <= 0) {
            throw new IllegalArgumentException("--rate must be positive");
        }
        if (count <= 0) {
            throw new IllegalArgumentException("--count must be positive");
        }
        validatePct("--duplicates", duplicatesPct);
        validatePct("--out-of-order", outOfOrderPct);
        validatePct("--dropped", droppedPct);
        validatePct("--faults", faultsPct);
        if (target == null || target.isBlank()) {
            throw new IllegalArgumentException("--target must not be blank");
        }
    }

    private static void validatePct(String name, double value) {
        if (value < 0.0 || value > 100.0) {
            throw new IllegalArgumentException(name + " must be between 0 and 100");
        }
    }

    public static SimulatorConfig parse(String[] args) {
        int chargers = 100;
        double rate = 10.0;
        int count = 100;
        double duplicates = 0.0;
        double outOfOrder = 0.0;
        double dropped = 0.0;
        double faults = 5.0;
        long seed = 42L;
        String target = "http://localhost:8080/api/v1/ingest/events";
        boolean dryRun = false;

        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            switch (arg) {
                case "--chargers" -> chargers = Integer.parseInt(requireValue(args, ++i, arg));
                case "--rate" -> rate = Double.parseDouble(requireValue(args, ++i, arg));
                case "--count" -> count = Integer.parseInt(requireValue(args, ++i, arg));
                case "--duplicates" -> duplicates = Double.parseDouble(requireValue(args, ++i, arg));
                case "--out-of-order" -> outOfOrder = Double.parseDouble(requireValue(args, ++i, arg));
                case "--dropped" -> dropped = Double.parseDouble(requireValue(args, ++i, arg));
                case "--faults" -> faults = Double.parseDouble(requireValue(args, ++i, arg));
                case "--seed" -> seed = Long.parseLong(requireValue(args, ++i, arg));
                case "--target" -> target = requireValue(args, ++i, arg);
                case "--dry-run" -> dryRun = true;
                default -> throw new IllegalArgumentException("Unknown option: " + arg);
            }
        }
        return new SimulatorConfig(
                chargers, rate, count, duplicates, outOfOrder, dropped, faults, seed, target, dryRun);
    }

    private static String requireValue(String[] args, int index, String flag) {
        if (index >= args.length) {
            throw new IllegalArgumentException("Missing value for " + flag);
        }
        return args[index];
    }
}
