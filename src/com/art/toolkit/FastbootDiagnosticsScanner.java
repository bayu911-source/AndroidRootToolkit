package com.art.toolkit;

import android.content.Context;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbInterface;
import android.hardware.usb.UsbManager;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Map;

public final class FastbootDiagnosticsScanner {

    private FastbootDiagnosticsScanner() {
    }

    public static FastbootDiagnosticsInfo scan(Context context) {
        FastbootDiagnosticsInfo info = new FastbootDiagnosticsInfo();
        Map<String, String> props = readProperties();

        info.flashLocked = value(props.get("ro.boot.flash.locked"));
        info.vbmetaState = value(props.get("ro.boot.vbmeta.device_state"));
        info.verifiedBootState = value(props.get("ro.boot.verifiedbootstate"));
        info.bootloaderVersion = value(props.get("ro.bootloader"));
        info.bootloaderAssessment = assess(
                info.flashLocked, info.vbmetaState, info.verifiedBootState);

        UsbManager manager = (UsbManager) context.getSystemService(
                Context.USB_SERVICE);
        if (manager == null) {
            info.fastbootUsbStatus = "USB Host service unavailable";
            info.usbDevices = "Unavailable";
        } else {
            HashMap<String, UsbDevice> devices = manager.getDeviceList();
            StringBuilder listing = new StringBuilder();
            int fastbootCandidates = 0;
            for (Map.Entry<String, UsbDevice> entry : devices.entrySet()) {
                UsbDevice device = entry.getValue();
                boolean candidate = false;
                listing.append("Device: ").append(device.getDeviceName())
                        .append("\nVID: 0x")
                        .append(hex(device.getVendorId()))
                        .append("  PID: 0x")
                        .append(hex(device.getProductId()))
                        .append("\nInterfaces: ")
                        .append(device.getInterfaceCount()).append("\n");

                for (int i = 0; i < device.getInterfaceCount(); i++) {
                    UsbInterface usbInterface = device.getInterface(i);
                    int cls = usbInterface.getInterfaceClass();
                    int sub = usbInterface.getInterfaceSubclass();
                    int protocol = usbInterface.getInterfaceProtocol();
                    listing.append("  IF ").append(i)
                            .append(": class=0x").append(hex(cls))
                            .append(", subclass=0x").append(hex(sub))
                            .append(", protocol=0x").append(hex(protocol))
                            .append("\n");
                    if (cls == 0xff && sub == 0x42 && protocol == 0x03) {
                        candidate = true;
                    }
                }
                if (candidate) {
                    fastbootCandidates++;
                    listing.append("  Possible Fastboot interface signature detected.\n");
                }
                listing.append("\n");
            }

            if (devices.size() == 0) {
                info.usbDevices = "No USB devices currently attached to this host";
                info.fastbootUsbStatus = "No external USB device detected";
            } else {
                info.usbDevices = listing.toString();
                info.fastbootUsbStatus = fastbootCandidates > 0
                        ? fastbootCandidates + " possible Fastboot USB interface(s) detected"
                        : "USB device(s) found, but no common Fastboot interface signature detected";
            }
        }

        info.limitation =
                "Bootloader properties are device/vendor dependent and may be hidden or misleading. "
                + "USB interface matching is only a heuristic and does not establish a Fastboot session. "
                + "A device connected to this phone is external; this app cannot inspect the host phone's "
                + "own bootloader over its own USB port. No USB interface is claimed and no Fastboot "
                + "command is sent. Unlock state should be confirmed using the device manufacturer's "
                + "documented procedure or a trusted host-side Fastboot tool.";
        return info;
    }

    private static Map<String, String> readProperties() {
        Map<String, String> values = new HashMap<String, String>();
        Process process = null;
        BufferedReader reader = null;
        try {
            process = Runtime.getRuntime().exec("getprop");
            reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream()));
            String line;
            while ((line = reader.readLine()) != null) {
                int middle = line.indexOf("]: [");
                int end = line.lastIndexOf(']');
                if (line.startsWith("[") && middle > 1 && end > middle + 3) {
                    values.put(line.substring(1, middle),
                            line.substring(middle + 4, end));
                }
            }
            reader.close();
            process.waitFor();
        } catch (Exception ignored) {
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

    private static String assess(String locked, String vbmeta, String verified) {
        boolean unlocked = "0".equals(locked)
                || "unlocked".equalsIgnoreCase(vbmeta)
                || "orange".equalsIgnoreCase(verified);
        boolean isLocked = "1".equals(locked)
                || "locked".equalsIgnoreCase(vbmeta)
                || "green".equalsIgnoreCase(verified);

        if (unlocked && isLocked) {
            return "INDETERMINATE - boot-state indicators conflict";
        }
        if (unlocked) {
            return "Indicators suggest an UNLOCKED boot state; confirm with vendor procedure";
        }
        if (isLocked) {
            return "Indicators suggest a LOCKED boot state; confirm with vendor procedure";
        }
        return "INDETERMINATE - required bootloader properties are missing or ambiguous";
    }

    private static String value(String value) {
        return value == null || value.trim().length() == 0
                ? "Unknown / not exposed" : value;
    }

    private static String hex(int value) {
        return String.format(java.util.Locale.US, "%04x", value & 0xffff);
    }
}
