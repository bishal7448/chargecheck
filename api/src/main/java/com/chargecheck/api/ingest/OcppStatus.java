package com.chargecheck.api.ingest;

import java.util.Set;

/**
 * Valid OCPP 1.6 ChargePointStatus values.
 */
public final class OcppStatus {

    public static final Set<String> VALID_VALUES = Set.of(
            "Available",
            "Preparing",
            "Charging",
            "SuspendedEVSE",
            "SuspendedEV",
            "Finishing",
            "Reserved",
            "Unavailable",
            "Faulted");

    private OcppStatus() {
    }

    public static boolean isValid(String status) {
        return status != null && VALID_VALUES.contains(status);
    }
}
