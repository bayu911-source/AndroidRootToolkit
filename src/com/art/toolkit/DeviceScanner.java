package com.art.toolkit;

import android.os.Build;

public final class DeviceScanner {

    private DeviceScanner() {
        // Utility class.
    }

    public static DeviceInfo scan() {
        DeviceInfo info = new DeviceInfo();

        info.manufacturer = safe(Build.MANUFACTURER);
        info.brand = safe(Build.BRAND);
        info.model = safe(Build.MODEL);
        info.device = safe(Build.DEVICE);
        info.product = safe(Build.PRODUCT);
        info.hardware = safe(Build.HARDWARE);
        info.board = safe(Build.BOARD);
        info.androidVersion = safe(Build.VERSION.RELEASE);
        info.sdk = Build.VERSION.SDK_INT;

        if (Build.VERSION.SDK_INT >= 23) {
            info.securityPatch = safe(Build.VERSION.SECURITY_PATCH);
        } else {
            info.securityPatch = "Not available on this Android version";
        }

        info.fingerprint = safe(Build.FINGERPRINT);
        info.bootloader = safe(Build.BOOTLOADER);
        info.cpuAbis = Build.SUPPORTED_ABIS;

        return info;
    }

    private static String safe(String value) {
        if (value == null || value.trim().length() == 0) {
            return "Unknown";
        }
        return value;
    }
}
