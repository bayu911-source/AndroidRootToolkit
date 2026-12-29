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

            while (entries.hasMoreElements()
                    && info.imageCandidates.size() < MAX_CANDIDATES) {
                ZipEntry entry = entries.nextElement();

                if (!entry.isDirectory()) {
                    String name = entry.getName();
                    String lower = name.toLowerCase(Locale.US);

                    if (isRelevantImage(lower)) {
                        info.imageCandidates.add(name);
                    }
                }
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
