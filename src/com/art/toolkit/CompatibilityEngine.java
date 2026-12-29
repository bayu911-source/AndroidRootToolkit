package com.art.toolkit;

public final class CompatibilityEngine {

    public static class Result {
        public String status;
        public String message;
        public String nextStep;
        public String profileId;
        public String profileName;
        public String profileNote;
        public int catalogVersion;
    }

    private CompatibilityEngine() {
        // Utility class.
    }

    public static Result analyze(DeviceInfo device) {
        Result result = new Result();
        result.catalogVersion = DeviceProfileDatabase.size();

        if (device == null
                || isUnknown(device.manufacturer)
                || isUnknown(device.model)
                || isUnknown(device.device)) {
            result.status = "NOT VERIFIED";
            result.message = "Required device identification data is incomplete.";
            result.nextStep = "Run Device Scanner again and inspect the Android build information.";
            result.profileName = "No OEM profile matched";
            result.profileNote = "Manufacturer and brand values are required for catalog lookup.";
            return result;
        }

        DeviceProfile profile = DeviceProfileDatabase.find(device);

        if (profile == null) {
            result.status = "OEM PROFILE NOT FOUND";
            result.message = "This manufacturer/brand is not present in the offline OEM catalog.";
            result.nextStep = "Record the exact manufacturer, brand and codename, then research the model using trusted device-specific sources.";
            result.profileName = "No OEM profile matched";
            result.profileNote = "A missing catalog entry does not mean the device cannot be rooted.";
            return result;
        }

        result.profileId = profile.id;
        result.profileName = profile.displayName;
        result.profileNote = profile.verificationNote;

        if (isUnknown(device.fingerprint)) {
            result.status = "NEEDS VERIFICATION";
            result.message = "An OEM family profile matched, but the firmware fingerprint is unavailable.";
            result.nextStep = "Collect the exact firmware build and verify the device-specific partition layout.";
            return result;
        }

        result.status = "OEM PROFILE FOUND - DEVICE NOT VERIFIED";
        result.message = "The OEM family is recognized in the offline catalog. No model-specific root compatibility is certified.";
        result.nextStep = "Verify exact model code, codename, region, chipset, firmware fingerprint, boot/init_boot layout and bootloader policy before considering any modification.";

        return result;
    }

    private static boolean isUnknown(String value) {
        return value == null
                || value.trim().length() == 0
                || "unknown".equalsIgnoreCase(value);
    }
}
