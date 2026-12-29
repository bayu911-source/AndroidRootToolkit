package com.art.toolkit;

import java.util.Locale;

/**
 * Conservative firmware-to-device comparison.
 *
 * Android boot headers do not normally identify the target model/codename.
 * A matching Android release is therefore only a weak consistency signal.
 */
public final class FirmwareDeviceCompatibilityChecker {

    public static class Result {
        public String status;
        public String deviceIdentity;
        public String firmwareIdentity;
        public String assessment;
        public String nextStep;
    }

    private FirmwareDeviceCompatibilityChecker() {
    }

    public static Result evaluate(
            DeviceInfo device,
            FirmwareInfo firmware,
            BootImageInfo image) {
        Result result = new Result();
        result.deviceIdentity = "Unavailable";
        result.firmwareIdentity = "Unavailable";

        if (device != null) {
            result.deviceIdentity = safe(device.manufacturer) + " / "
                    + safe(device.model) + " / codename "
                    + safe(device.device) + " / Android "
                    + safe(device.androidVersion);
        }

        if (firmware != null) {
            result.firmwareIdentity = safe(firmware.fileName)
                    + " / " + safe(firmware.imageType);
        }

        if (device == null || firmware == null) {
            result.status = "INSUFFICIENT DATA";
            result.assessment = "Device or firmware metadata is unavailable.";
            result.nextStep = "Scan the device and select the firmware file again.";
            return result;
        }

        if (image == null) {
            result.status = "INSUFFICIENT DATA - DEVICE NOT VERIFIED";
            result.assessment = "The selected file does not expose a parsed boot image header. ZIP entry names and checksums do not identify the target device.";
            result.nextStep = "Extract the exact boot-related image from a trusted package and inspect it. Obtain official model/codename/region/build metadata separately.";
            return result;
        }

        if (!image.recognized || image.vendorBootImage
                || image.headerVersion < 0 || image.headerVersion > 4) {
            result.status = "INSUFFICIENT DATA - DEVICE NOT VERIFIED";
            result.assessment = "This image type/header does not provide a usable Android boot OS-version field for comparison.";
            result.nextStep = "Verify the exact firmware package against the manufacturer's model-specific release documentation.";
            return result;
        }

        String encoded = image.osVersion;
        if (isUnknown(encoded) || "Not encoded".equalsIgnoreCase(encoded)) {
            result.status = "INSUFFICIENT DATA - DEVICE NOT VERIFIED";
            result.assessment = "The boot header does not encode an Android OS version. No model/codename match can be established.";
            result.nextStep = "Compare the package's official device codename, region, build fingerprint and firmware release notes.";
            return result;
        }

        String deviceVersion = device.androidVersion;
        int firmwareMajor = parseMajor(encoded);
        int deviceMajor = parseMajor(deviceVersion);

        if (firmwareMajor < 0 || deviceMajor < 0) {
            result.status = "VERSION COMPARISON UNAVAILABLE";
            result.assessment = "The device Android release or encoded image release could not be parsed reliably.";
            result.nextStep = "Check the exact build number and device variant in official firmware metadata.";
            return result;
        }

        result.firmwareIdentity = safe(firmware.fileName)
                + " / boot OS " + encoded
                + " / security patch " + safe(image.securityPatch);

        if (firmwareMajor != deviceMajor) {
            result.status = "ANDROID MAJOR VERSION MISMATCH";
            result.assessment = "The boot image encodes Android " + firmwareMajor
                    + " while the running device reports Android " + deviceMajor
                    + ". This is a mismatch signal, not proof of model incompatibility.";
            result.nextStep = "Do not treat this image as a match. Verify whether it belongs to a different firmware release or intended upgrade/downgrade path.";
            return result;
        }

        result.status = "ANDROID MAJOR VERSION MATCH - DEVICE NOT VERIFIED";
        result.assessment = "The encoded Android major version is consistent with the running device. Boot headers do not prove target model, codename, region, build fingerprint, partition layout or bootloader compatibility.";
        result.nextStep = "Confirm exact model code, codename, region and firmware build from an authoritative package source before any use.";
        return result;
    }

    private static int parseMajor(String value) {
        if (isUnknown(value)) {
            return -1;
        }
        String trimmed = value.trim();
        int dot = trimmed.indexOf('.');
        String first = dot >= 0 ? trimmed.substring(0, dot) : trimmed;
        try {
            return Integer.parseInt(first);
        } catch (Exception ignored) {
            return -1;
        }
    }

    private static boolean isUnknown(String value) {
        return value == null || value.trim().length() == 0
                || "unknown".equalsIgnoreCase(value);
    }

    private static String safe(String value) {
        return isUnknown(value) ? "Unknown" : value;
    }
}
