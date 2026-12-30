package com.art.toolkit;

import android.content.Context;
import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Enumeration;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Read-only firmware analyzer.
 *
 * SHA-256 is calculated from the selected bytes. For ZIP files, the archive
 * is temporarily copied to the app cache so ZipFile can inspect its central
 * directory without decompressing or extracting archive entries.
 */
public final class FirmwareAnalyzer {

    private static final int BUFFER_SIZE = 16384;
    private static final int MAX_CANDIDATES = 100;
    private static final int MAX_OTA_METADATA_BYTES = 65536;

    private FirmwareAnalyzer() {
        // Utility class.
    }

    public static FirmwareInfo analyze(
            Context context,
            Uri uri) throws Exception {

        if (context == null || uri == null) {
            throw new IllegalArgumentException("A valid file URI is required.");
        }

        ContentResolver resolver = context.getContentResolver();
        FirmwareInfo info = new FirmwareInfo();
        info.fileName = getDisplayName(resolver, uri);

        String lowerName = info.fileName.toLowerCase(Locale.US);
        info.imageType = identifyImageType(lowerName);
        boolean isZip = lowerName.endsWith(".zip");
        info.containerType = isZip
                ? "ZIP archive"
                : "Single file / unknown container";

        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        File temporaryZip = null;
        InputStream input = resolver.openInputStream(uri);

        if (input == null) {
            throw new IllegalStateException("Android could not open the selected file.");
        }

        FileOutputStream tempOutput = null;

        try {
            if (isZip) {
                temporaryZip = File.createTempFile(
                        "art-firmware-", ".zip", context.getCacheDir());
                tempOutput = new FileOutputStream(temporaryZip);
            }

            byte[] buffer = new byte[BUFFER_SIZE];
            int count;

            while ((count = input.read(buffer)) != -1) {
                digest.update(buffer, 0, count);
                info.sizeBytes += count;

                if (tempOutput != null) {
                    tempOutput.write(buffer, 0, count);
                }
            }

            if (tempOutput != null) {
                tempOutput.flush();
            }
        } finally {
            input.close();
            if (tempOutput != null) {
                tempOutput.close();
            }
        }

        try {
            info.sha256 = toHex(digest.digest());

            if (isZip && temporaryZip != null) {
                scanZipEntries(temporaryZip, info);
            } else if (!"Unknown image type".equals(info.imageType)) {
                info.imageCandidates.add(info.fileName);
            }

            if ("Unknown image type".equals(info.imageType) && !isZip) {
                info.assessment =
                        "File hashed successfully, but its filename is not a recognized Android boot image.";
            } else {
                info.assessment =
                        "File metadata and SHA-256 calculated. Firmware compatibility is not established by this analysis.";
            }

            info.warning =
                    "A matching filename or checksum does not prove that an image belongs to this device or firmware build. Do not flash based on this report.";

            return info;
        } finally {
            if (temporaryZip != null && temporaryZip.exists()) {
                temporaryZip.delete();
            }
        }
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
        if (name.endsWith("/init_boot.img") || name.equals("init_boot.img")) {
            return "init_boot.img";
        }
        if (name.endsWith("/vendor_boot.img") || name.equals("vendor_boot.img")) {
            return "vendor_boot.img";
        }
        if (name.endsWith("/boot.img") || name.equals("boot.img")) {
            return "boot.img";
        }
        if (name.endsWith("/recovery.img") || name.equals("recovery.img")) {
            return "recovery.img";
        }
        if (name.endsWith("/dtbo.img") || name.equals("dtbo.img")) {
            return "dtbo.img";
        }
        if (name.endsWith("/vbmeta.img") || name.equals("vbmeta.img")) {
            return "vbmeta.img";
        }
        return "Unknown image type";
    }

    private static void scanZipEntries(
            File archive,
            FirmwareInfo info) throws Exception {

        ZipFile zip = new ZipFile(archive);
        try {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            info.otaMetadataStatus = "No recognized OTA metadata entry found";
            info.otaMetadataSummary = "Metadata unavailable";

            while (entries.hasMoreElements()
                    && info.imageCandidates.size() < MAX_CANDIDATES) {
                ZipEntry entry = entries.nextElement();

                if (!entry.isDirectory()) {
                    String name = entry.getName();
                    String lower = name.toLowerCase(Locale.US);

                    if (isRelevantImage(lower)) {
                        info.imageCandidates.add(name);
                    }
                    if (isOtaMetadataEntry(lower)) {
                        readOtaMetadata(zip, entry, info);
                    }
                }
            }
        } finally {
            zip.close();
        }
    }


    private static boolean isOtaMetadataEntry(String name) {
        return name.equals("meta-inf/com/android/metadata")
                || name.equals("meta-inf/com/android/metadata.pb")
                || name.equals("metadata");
    }

    /**
     * Reads only a small allowlisted set of text metadata fields.
     * The decompressed read is strictly capped to limit archive-bomb exposure.
     */
    private static void readOtaMetadata(
            ZipFile zip, ZipEntry entry, FirmwareInfo info) throws Exception {

        if (entry.getSize() > MAX_OTA_METADATA_BYTES) {
            info.otaMetadataStatus = "Metadata entry exceeds 64 KiB safety limit";
            info.otaMetadataSummary = "Not parsed";
            return;
        }

        InputStream stream = zip.getInputStream(entry);
        StringBuilder data = new StringBuilder();
        try {
            byte[] buffer = new byte[4096];
            int total = 0;
            int count;
            while ((count = stream.read(buffer)) != -1) {
                total += count;
                if (total > MAX_OTA_METADATA_BYTES) {
                    info.otaMetadataStatus = "Metadata entry exceeded 64 KiB while reading";
                    info.otaMetadataSummary = "Not parsed";
                    return;
                }
                data.append(new String(buffer, 0, count, "UTF-8"));
            }
        } finally {
            stream.close();
        }

        String[] allowed = new String[] {
            "ota-type", "pre-device", "post-build", "post-build-incremental",
            "post-sdk-level", "post-security-patch-level", "post-timestamp",
            "pre-build", "pre-build-incremental", "pre-sdk-level"
        };
        StringBuilder summary = new StringBuilder();
        String[] lines = data.toString().split("\\r?\\n");
        for (int i = 0; i < lines.length; i++) {
            int separator = lines[i].indexOf('=');
            if (separator <= 0) {
                continue;
            }
            String key = lines[i].substring(0, separator).trim();
            for (int j = 0; j < allowed.length; j++) {
                if (allowed[j].equals(key)) {
                    String value = lines[i].substring(separator + 1).trim();
                    if (value.length() > 512) {
                        value = value.substring(0, 512) + "...";
                    }
                    if (summary.length() > 0) {
                        summary.append("\\n");
                    }
                    summary.append(key).append(" = ").append(value);
                    break;
                }
            }
        }

        info.otaMetadataStatus = "Text metadata entry inspected (allowlisted fields only)";
        info.otaMetadataSummary = summary.length() == 0
                ? "No recognized key/value fields found"
                : summary.toString();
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
