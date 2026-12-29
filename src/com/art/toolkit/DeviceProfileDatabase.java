package com.art.toolkit;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Offline OEM catalog for compatibility research.
 *
 * Entries identify manufacturer families only. They do not claim that a
 * particular model, region, firmware build, bootloader or root method works.
 */
public final class DeviceProfileDatabase {

    public static final String DATABASE_VERSION = "0.2.0";
    private static final List<DeviceProfile> PROFILES =
            new ArrayList<DeviceProfile>();

    static {
        add("samsung", "Samsung",
                new String[] {"samsung"},
                "Confirm exact model code, Exynos/Snapdragon variant, region, firmware and OEM bootloader policy.");

        add("xiaomi-family", "Xiaomi / Redmi / POCO",
                new String[] {"xiaomi", "redmi", "poco"},
                "Confirm exact product codename, regional variant, firmware branch and current bootloader unlock policy.");

        add("google", "Google Pixel",
                new String[] {"google"},
                "Confirm exact Pixel model, carrier restrictions, factory image build and bootloader policy.");

        add("oneplus", "OnePlus",
                new String[] {"oneplus"},
                "Confirm exact model and regional variant, OxygenOS build and bootloader policy.");

        add("oppo", "OPPO",
                new String[] {"oppo"},
                "Confirm exact model, region, firmware package availability and bootloader policy.");

        add("realme", "realme",
                new String[] {"realme"},
                "Confirm exact model and region; unlock procedures and firmware availability vary by device.");

        add("vivo", "vivo",
                new String[] {"vivo"},
                "Confirm exact model, region and manufacturer-supported bootloader procedure.");

        add("infinix", "Infinix",
                new String[] {"infinix"},
                "Confirm exact model/codename, chipset, firmware build and bootloader policy.");

        add("tecno", "TECNO",
                new String[] {"tecno"},
                "Confirm exact model/codename, chipset, firmware build and bootloader policy.");

        add("motorola", "Motorola",
                new String[] {"motorola"},
                "Check exact model eligibility and official bootloader unlock terms; carrier variants may differ.");

        add("asus", "ASUS",
                new String[] {"asus"},
                "Confirm exact model and whether the manufacturer still provides an applicable unlock path.");

        add("sony", "Sony",
                new String[] {"sony", "sony ericsson"},
                "Confirm exact model, bootloader unlockability and matching official firmware.");

        add("nothing", "Nothing",
                new String[] {"nothing"},
                "Confirm exact model, region, firmware build and official bootloader instructions.");

        add("huawei", "Huawei",
                new String[] {"huawei"},
                "Do not assume an official unlock path exists; verify current manufacturer policy and exact model.");

        add("honor", "HONOR",
                new String[] {"honor"},
                "Confirm exact model, region and current manufacturer bootloader policy.");

        add("lenovo", "Lenovo",
                new String[] {"lenovo"},
                "Confirm exact model, regional firmware and bootloader policy.");

        add("hmd-nokia", "HMD / Nokia",
                new String[] {"hmd global", "hmd", "nokia"},
                "Confirm exact model and whether an official unlock method is available.");
    }

    private DeviceProfileDatabase() {
        // Utility class.
    }

    private static void add(
            String id,
            String name,
            String[] aliases,
            String note) {
        PROFILES.add(new DeviceProfile(
                id, name, aliases, note, false));
    }

    public static DeviceProfile find(DeviceInfo device) {
        if (device == null) {
            return null;
        }

        DeviceProfile byManufacturer =
                findByName(device.manufacturer);
        if (byManufacturer != null) {
            return byManufacturer;
        }

        return findByName(device.brand);
    }

    public static DeviceProfile findByName(String value) {
        String normalized = normalize(value);
        if (normalized.length() == 0) {
            return null;
        }

        for (DeviceProfile profile : PROFILES) {
            for (String alias : profile.aliases) {
                if (normalized.equals(normalize(alias))) {
                    return profile;
                }
            }
        }
        return null;
    }

    public static List<DeviceProfile> getAll() {
        return new ArrayList<DeviceProfile>(PROFILES);
    }

    public static int size() {
        return PROFILES.size();
    }

    private static String normalize(String value) {
        if (value == null) {
            return "";
        }
        return value.toLowerCase(Locale.US)
                .replaceAll("[^a-z0-9]", "");
    }
}
