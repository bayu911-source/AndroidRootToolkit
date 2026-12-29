package com.art.toolkit;

import android.content.Context;
import android.content.pm.PackageManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.List;

public final class MagiskEnvironmentScanner {

    private static final String[] MARKER_PATHS = {
        "/sbin/.magisk",
        "/debug_ramdisk/.magisk",
        "/dev/.magisk.unblock",
        "/data/adb/magisk",
        "/data/adb/modules",
        "/data/adb/service.d",
        "/data/adb/post-fs-data.d"
    };

    private MagiskEnvironmentScanner() {
    }

    public static MagiskEnvironmentInfo scan(Context context) {
        MagiskEnvironmentInfo info = new MagiskEnvironmentInfo();

        try {
            context.getPackageManager().getPackageInfo(
                    "com.topjohnwu.magisk", 0);
            info.magiskAppStatus =
                    "Known official package ID is installed";
        } catch (PackageManager.NameNotFoundException missing) {
            info.magiskAppStatus =
                    "Known official package ID not found or not visible";
        } catch (Exception error) {
            info.magiskAppStatus =
                    "Package check unavailable: "
                    + error.getClass().getSimpleName();
        }

        List<String> present = new ArrayList<String>();
        List<String> inaccessible = new ArrayList<String>();
        for (int i = 0; i < MARKER_PATHS.length; i++) {
            File marker = new File(MARKER_PATHS[i]);
            if (marker.exists()) {
                present.add(MARKER_PATHS[i]);
                if (marker.isDirectory() && !marker.canRead()) {
                    inaccessible.add(MARKER_PATHS[i]
                            + " (directory unreadable)");
                }
            }
        }

        if (present.size() == 0) {
            info.filesystemMarkers =
                    "No known marker paths visible to this app";
        } else {
            info.filesystemMarkers = join(present);
        }
        if (inaccessible.size() > 0) {
            info.filesystemMarkers += "\nUnreadable: "
                    + join(inaccessible);
        }

        info.mountHints = inspectMountInfo();
        info.zygiskStatus =
                "Not directly verifiable from an ordinary app sandbox. "
                + "No definitive Zygisk runtime or enabled-state API is exposed.";
        info.limitations =
                "These are heuristic indicators, not proof of Magisk or Zygisk. "
                + "Package visibility, SELinux and Android sandbox restrictions "
                + "can hide files and mounts. A missing marker does not prove "
                + "Magisk is absent. A visible marker does not prove root works. "
                + "No root command was executed and no file or setting was changed.";
        return info;
    }

    private static String inspectMountInfo() {
        BufferedReader reader = null;
        List<String> hints = new ArrayList<String>();
        try {
            reader = new BufferedReader(
                    new FileReader("/proc/self/mountinfo"));
            String line;
            int scanned = 0;
            while ((line = reader.readLine()) != null && scanned < 3000) {
                scanned++;
                String lower = line.toLowerCase(java.util.Locale.US);
                if (lower.contains("magisk")
                        || lower.contains("/.magisk")
                        || lower.contains("/data/adb/modules")) {
                    if (hints.size() < 12) {
                        hints.add(line.length() > 220
                                ? line.substring(0, 220) : line);
                    }
                }
            }
        } catch (Exception error) {
            return "Unavailable: " + error.getClass().getSimpleName();
        } finally {
            try {
                if (reader != null) reader.close();
            } catch (Exception ignored) {
            }
        }
        return hints.size() == 0
                ? "No Magisk-related mount entries visible in this process"
                : join(hints);
    }

    private static String join(List<String> values) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) out.append("\n");
            out.append(values.get(i));
        }
        return out.toString();
    }
}
