package com.art.toolkit;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Exact-codename identity reference catalog.
 *
 * Chipset/model references help identify a device; they do not establish
 * bootloader unlockability, firmware compatibility or a working root method.
 */
public final class DeviceSpecificProfileDatabase {
    public static final String DATABASE_VERSION = "1.3.0";
    private static final List<DeviceSpecificProfile> PROFILES =
            new ArrayList<DeviceSpecificProfile>();

    static {
        add("pixel-6", "Google", "Pixel 6", "oriole",
                "Google Tensor (1st generation)");
        add("pixel-6-pro", "Google", "Pixel 6 Pro", "raven",
                "Google Tensor (1st generation)");
        add("pixel-6a", "Google", "Pixel 6a", "bluejay",
                "Google Tensor (1st generation)");
        add("pixel-7", "Google", "Pixel 7", "panther",
                "Google Tensor G2");
        add("pixel-7-pro", "Google", "Pixel 7 Pro", "cheetah",
                "Google Tensor G2");
        add("pixel-7a", "Google", "Pixel 7a", "lynx",
                "Google Tensor G2");
        add("pixel-8", "Google", "Pixel 8", "shiba",
                "Google Tensor G3");
        add("pixel-8-pro", "Google", "Pixel 8 Pro", "husky",
                "Google Tensor G3");
        add("pixel-8a", "Google", "Pixel 8a", "akita",
                "Google Tensor G3");
    }

    private DeviceSpecificProfileDatabase() {
    }

    private static void add(
            String id, String manufacturer, String model,
            String codename, String chipset) {
        PROFILES.add(new DeviceSpecificProfile(
                id, manufacturer, model, codename, chipset,
                "IDENTITY REFERENCE ONLY",
                "Model/codename/chipset mapping is an identification aid. "
                + "No root method, bootloader policy or firmware build is certified."));
    }

    public static DeviceSpecificProfile find(DeviceInfo device) {
        if (device == null || !isGoogle(device.manufacturer, device.brand)) {
            return null;
        }

        String codename = normalize(device.device);
        if (codename.length() == 0) {
            return null;
        }

        for (DeviceSpecificProfile profile : PROFILES) {
            if (codename.equals(normalize(profile.codename))) {
                return profile;
            }
        }
        return null;
    }

    public static List<DeviceSpecificProfile> getAll() {
        return new ArrayList<DeviceSpecificProfile>(PROFILES);
    }

    public static int size() {
        return PROFILES.size();
    }

    private static boolean isGoogle(String manufacturer, String brand) {
        return "google".equals(normalize(manufacturer))
                || "google".equals(normalize(brand));
    }

    private static String normalize(String value) {
        if (value == null) {
            return "";
        }
        return value.toLowerCase(Locale.US)
                .replaceAll("[^a-z0-9]", "");
    }
}
