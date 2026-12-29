package com.art.toolkit;

import android.content.Context;
import android.provider.Settings;
import android.os.Build;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;

public final class RootEnvironmentScanner {

    private static final String[] SU_PATHS = {
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/system/sbin/su",
        "/vendor/bin/su",
        "/system_ext/bin/su",
        "/product/bin/su",
        "/debug_ramdisk/su",
        "/system/bin/.ext/.su"
    };

    private RootEnvironmentScanner() {
    }

    public static RootEnvironmentInfo scan(Context context) {
        RootEnvironmentInfo info = new RootEnvironmentInfo();

        List<String> found = new ArrayList<String>();
        for (int i = 0; i < SU_PATHS.length; i++) {
            File candidate = new File(SU_PATHS[i]);
            if (candidate.exists() && candidate.isFile()) {
                found.add(SU_PATHS[i]);
            }
        }

        if (found.size() > 0) {
            info.suBinaryStatus = "Known su binary path detected";
            info.suBinaryLocations = join(found);
        } else {
            info.suBinaryStatus = "No known su binary found in checked paths";
            info.suBinaryLocations = "None detected";
        }

        info.buildType = safe(Build.TYPE);
        info.buildTags = safe(Build.TAGS);

        try {
            int enabled = Settings.Global.getInt(
                    context.getContentResolver(),
                    Settings.Global.ADB_ENABLED, 0);
            info.adbStatus = enabled == 1
                    ? "USB debugging enabled"
                    : "USB debugging disabled";
        } catch (Exception error) {
            info.adbStatus = "Unavailable: " + error.getClass().getSimpleName();
        }

        Map<String, String> properties = readSystemProperties();
        info.adbTcpPort = firstUseful(
                properties.get("service.adb.tcp.port"),
                properties.get("persist.adb.tcp.port"));
        if (isEmpty(info.adbTcpPort) || "0".equals(info.adbTcpPort)) {
            info.adbTcpPort = "No active ADB TCP port reported";
        }
        info.usbConfig = valueOrUnknown(
                properties.get("persist.sys.usb.config"));
        info.bootloaderLock = valueOrUnknown(
                properties.get("ro.boot.flash.locked"));
        info.vbmetaDeviceState = valueOrUnknown(
                properties.get("ro.boot.vbmeta.device_state"));
        info.verifiedBootState = valueOrUnknown(
                properties.get("ro.boot.verifiedbootstate"));
        info.debuggable = valueOrUnknown(
                properties.get("ro.debuggable"));

        info.selinuxStatus = readSelinuxStatus();
        info.warning = "Read-only indicators only. A missing su binary does not prove that root is unavailable; a detected binary does not prove that root access works. Bootloader properties may be absent, vendor-specific or spoofed. ADB enabled does not mean an ADB host is connected.";
        return info;
    }

    private static Map<String, String> readSystemProperties() {
        Map<String, String> values = new HashMap<String, String>();
        Process process = null;
        BufferedReader reader = null;
        try {
            process = Runtime.getRuntime().exec("getprop");
            reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream()));
            String line;
            while ((line = reader.readLine()) != null) {
                int start = line.indexOf('[');
                int middle = line.indexOf("]: [");
                int end = line.lastIndexOf(']');
                if (start == 0 && middle > start && end > middle + 3) {
                    String key = line.substring(start + 1, middle);
                    String value = line.substring(middle + 4, end);
                    values.put(key, value);
                }
            }
            reader.close();
            process.waitFor();
        } catch (Exception ignored) {
            // Missing properties are reported as unavailable.
        } finally {
            try {
                if (reader != null) reader.close();
            } catch (Exception ignored) {
            }
            if (process != null) {
                try {
                    process.destroy();
                } catch (Exception ignored) {
                }
            }
        }
        return values;
    }

    private static String readSelinuxStatus() {
        File enforce = new File("/sys/fs/selinux/enforce");
        if (!enforce.exists() || !enforce.canRead()) {
            return "Unavailable";
        }
        FileInputStream input = null;
        try {
            input = new FileInputStream(enforce);
            int value = input.read();
            if (value == '1') return "Enforcing";
            if (value == '0') return "Permissive";
            return "Unknown";
        } catch (Exception error) {
            return "Unavailable";
        } finally {
            try {
                if (input != null) input.close();
            } catch (Exception ignored) {
            }
        }
    }

    private static String firstUseful(String first, String second) {
        if (!isEmpty(first) && !"0".equals(first)) return first;
        if (!isEmpty(second)) return second;
        return "Unknown";
    }

    private static String valueOrUnknown(String value) {
        return isEmpty(value) ? "Unknown / not exposed" : value;
    }

    private static boolean isEmpty(String value) {
        return value == null || value.trim().length() == 0;
    }

    private static String safe(String value) {
        return isEmpty(value) ? "Unknown" : value;
    }

    private static String join(List<String> values) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) result.append(", ");
            result.append(values.get(i));
        }
        return result.toString();
    }
}
