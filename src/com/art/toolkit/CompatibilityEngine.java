package com.art.toolkit;

public final class CompatibilityEngine {

    public static class Result {
        public String status;
        public String message;
        public String nextStep;
    }

    private CompatibilityEngine() {
        // Utility class.
    }

    public static Result analyze(DeviceInfo device) {
        Result result = new Result();

        if (device == null
                || isUnknown(device.manufacturer)
                || isUnknown(device.model)
                || isUnknown(device.device)) {
            result.status = "NOT VERIFIED";
            result.message = "Required device identification data is incomplete.";
            result.nextStep = "Run Device Scanner again and inspect the Android build information.";
            return result;
        }

        if (isUnknown(device.fingerprint)) {
            result.status = "NOT VERIFIED";
            result.message = "Build fingerprint is unavailable.";
            result.nextStep = "Collect the exact firmware build details before researching a root method.";
            return result;
        }

        result.status = "NEEDS VERIFICATION";
        result.message = "Device information was read successfully. A safe root method has not been verified.";
        result.nextStep = "Verify exact codename, regional variant, firmware build, partition layout, boot image provenance and bootloader policy.";

        return result;
    }

    private static boolean isUnknown(String value) {
        return value == null
                || value.trim().length() == 0
                || "unknown".equalsIgnoreCase(value);
    }
}
