package com.art.toolkit;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Read-only firmware file analyzer.
 *
 * It calculates a SHA-256 digest for the selected file and, for ZIP files,
 * lists relevant image entry names. It never extracts, patches or flashes data.
 */
public final class FirmwareAnalyzer {

    private static final int BUFFER_SIZE = 16384;
    private static final int MAX_CANDIDATES = 100;

    private FirmwareAnalyzer() {
        // Utility class.
    }

    public static FirmwareInfo analyze(
            ContentResolver resolver,
            Uri uri) throws Exception {

        if (resolver == null || uri == null) {
            throw new IllegalArgumentException("A valid file URI is required.");
        }

        FirmwareInfo info = new FirmwareInfo();
        info.fileName = getDisplayName(resolver, uri);

        String lowerName = info.fileName.toLowerCase(Locale.US);
        info.imageType = identifyImageType(lowerName);
        info.containerType = lowerName.endsWith(".zip")
                ? "ZIP archive"
                : "Single file / unknown container";

        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        InputStream input = resolver.openInputStream(uri);

        if (input == null) {
            throw new IllegalStateException("Android could not open the selected file.");
        }

        try {
            byte[] buffer = new byte[BUFFER_SIZE];
            int count;

            while ((count = input.read(buffer)) != -1) {
                digest.update(buffer, 0, count);
                info.sizeBytes += count;
            }
        } finally {
            input.close();
        }

        info.sha256 = toHex(digest.digest());

        if ("ZIP archive".equals(info.containerType)) {
            scanZipEntries(resolver, uri, info);
        } else if (!"Unknown image type".equals(info.imageType)) {
            info.imageCandidates.add(info.fileName);
        }

        if ("Unknown image type".equals(info.imageType)
                && !"ZIP archive".equals(info.containerType)) {
            info.assessment =
                    "File hashed successfully, but its filename is not a recognized Android boot image.";
        } else {
            info.assessment =
                    "File metadata and SHA-256 calculated. Firmware compatibility is not established by this analysis.";
        }

        info.warning =
                "A matching filename or checksum does not prove that an image belongs to this device or firmware build. Do not flash based on this report.";

        return info;
    }

    private static String getDisplayName(
            ContentResolver resolver,
            Uri uri) {

        Cursor cursor = null;
        try {
            cursor = resolver.query(
                    uri,
                    new String[] { OpenableColumns.DISPLAY_NAME },
                    null,
                    null,
                    null);

            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) {
                    String name = cursor.getString(index);
                    if (name != null && name.length() > 0) {
                        return name;
                    }
                }
            }
        } catch (Exception ignored) {
            // Fall back to the final URI segment.
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }

        String segment = uri.getLastPathSegment();
        return segment == null ? "selected-firmware-file" : segment;
    }

    private static String identifyImageType(String name) {
        if (name.endsWith("/init_boot.img")
                || name.equals("init_boot.img")) {
            return "init_boot.img";
        }
        if (name.endsWith("/vendor_boot.img")
                || name.equals("vendor_boot.img")) {
            return "vendor_boot.img";
        }
        if (name.endsWith("/boot.img")
                || name.equals("boot.img")) {
            return "boot.img";
        }
        if (name.endsWith("/recovery.img")
                || name.equals("recovery.img")) {
            return "recovery.img";
        }
        if (name.endsWith("/dtbo.img")
                || name.equals("dtbo.img")) {
            return "dtbo.img";
        }
        if (name.endsWith("/vbmeta.img")
                || name.equals("vbmeta.img")) {
            return "vbmeta.img";
        }
        return "Unknown image type";
    }

    private static void scanZipEntries(
            ContentResolver resolver,
            Uri uri,
            FirmwareInfo info) throws Exception {

        InputStream raw = resolver.openInputStream(uri);
        if (raw == null) {
            throw new IllegalStateException("Could not reopen ZIP archive.");
        }

        ZipInputStream zip = new ZipInputStream(raw);
        try {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (!entry.isDirectory()) {
                    String name = entry.getName();
                    String lower = name.toLowerCase(Locale.US);

                    if (isRelevantImage(lower)
                            && info.imageCandidates.size() < MAX_CANDIDATES) {
                        info.imageCandidates.add(name);
                    }
                }
                zip.closeEntry();
            }
        } finally {
            zip.close();
        }
    }

    private static boolean isRelevantImage(String name) {
        return name.endsWith("boot.img")
                || name.endsWith("init_boot.img")
                || name.endsWith("vendor_boot.img")
                || name.endsWith("recovery.img")
                || name.endsWith("dtbo.img")
                || name.endsWith("vbmeta.img")
                || name.endsWith("payload.bin");
    }

    private static String toHex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (int i = 0; i < bytes.length; i++) {
            result.append(String.format(
                    Locale.US, "%02x", bytes[i] & 0xff));
        }
        return result.toString();
    }
}
