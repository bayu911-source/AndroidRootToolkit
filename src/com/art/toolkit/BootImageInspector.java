package com.art.toolkit;

import android.content.Context;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.util.Locale;

/**
 * Read-only Android boot image inspector.
 *
 * The selected document is copied to private cache to permit bounded,
 * random-access parsing. No image bytes are modified and the temporary copy
 * is deleted after inspection.
 */
public final class BootImageInspector {

    private static final int COPY_BUFFER = 16384;
    private static final long LEGACY_MIN_HEADER = 608L;
    private static final long V3_HEADER_SIZE = 1580L;
    private static final long V4_HEADER_SIZE = 1584L;
    private static final long LEGACY_HEADER_SIZE_V0 = 1632L;
    private static final long LEGACY_HEADER_SIZE_V1 = 1648L;
    private static final long LEGACY_HEADER_SIZE_V2 = 1660L;

    private BootImageInspector() {
        // Utility class.
    }

    public static BootImageInfo inspect(Context context, Uri uri)
            throws Exception {
        if (context == null || uri == null) {
            throw new IllegalArgumentException("A valid image URI is required.");
        }

        File temp = File.createTempFile(
                "art-boot-inspect-", ".img", context.getCacheDir());

        try {
            copyToFile(context, uri, temp);
            return inspectFile(temp);
        } finally {
            if (temp.exists()) {
                temp.delete();
            }
        }
    }

    private static void copyToFile(
            Context context, Uri uri, File destination) throws Exception {
        InputStream input = context.getContentResolver().openInputStream(uri);
        if (input == null) {
            throw new IllegalStateException("Cannot open selected image.");
        }

        FileOutputStream output = null;
        try {
            output = new FileOutputStream(destination);
            byte[] buffer = new byte[COPY_BUFFER];
            int count;
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
            output.flush();
        } finally {
            input.close();
            if (output != null) {
                output.close();
            }
        }
    }

    private static BootImageInfo inspectFile(File file) throws Exception {
        BootImageInfo info = new BootImageInfo();
        info.fileSize = file.length();
        info.warning = "Header inspection is structural only. It does not establish device, region, firmware or bootloader compatibility.";

        RandomAccessFile input = new RandomAccessFile(file, "r");
        try {
            if (input.length() < 4) {
                info.validation = "File is too small to contain a recognized Android image header.";
                info.avbStatus = "Not inspected";
                return info;
            }

            byte[] first = readBytes(input, 0, (int) Math.min(8, input.length()));
            String firstText = new String(first, "US-ASCII");
            info.magic = firstText;

            if (startsWith(first, "ANDROID!")) {
                parseBootImage(input, info);
            } else if (startsWith(first, "VNDRBOOT")) {
                parseVendorBootImage(input, info);
            } else if (startsWith(first, "AVB0")) {
                parseVbmeta(input, info);
            } else {
                info.recognized = false;
                info.format = "Unknown image format";
                info.validation = "No Android boot image or AVB0 magic found at file offset 0.";
                info.avbStatus = inspectAvbFooter(input)
                        ? "AVB footer marker detected"
                        : "No AVB footer marker detected";
            }

            if (info.recognized && info.avbStatus == null) {
                info.avbStatus = inspectAvbFooter(input)
                        ? "AVB footer marker detected; signature not verified"
                        : "No AVB footer marker detected";
            }

            return info;
        } finally {
            input.close();
        }
    }

    private static void parseBootImage(
            RandomAccessFile input, BootImageInfo info) throws Exception {
        info.recognized = true;

        if (input.length() < LEGACY_MIN_HEADER) {
            info.format = "Truncated Android boot image";
            info.validation = "ANDROID! magic exists, but the file is too small for safe header inspection.";
            return;
        }

        long headerVersion = u32(input, 40);
        if (headerVersion > 4) {
            info.format = "Android boot image (unknown header version)";
            info.headerVersion = (int) headerVersion;
            info.validation = "Header version is newer than the parser supports.";
            return;
        }

        long kernelSize = u32(input, 8);
        long ramdiskSize;
        long secondSize = 0;
        long pageSize;
        long osVersionRaw;

        if (headerVersion <= 2) {
            ramdiskSize = u32(input, 16);
            secondSize = u32(input, 24);
            pageSize = u32(input, 36);
            osVersionRaw = u32(input, 44);
        } else {
            ramdiskSize = u32(input, 12);
            pageSize = 4096L;
            osVersionRaw = u32(input, 16);
        }

        info.headerVersion = (int) headerVersion;
        info.kernelSize = kernelSize;
        info.ramdiskSize = ramdiskSize;
        info.secondSize = secondSize;
        info.osVersionRaw = osVersionRaw;
        info.osVersion = decodeOsVersion(osVersionRaw);
        info.securityPatch = decodeSecurityPatch(osVersionRaw);

        if (headerVersion <= 2) {
            info.format = "Legacy Android boot image (header v" + headerVersion + ")";
            info.pageSize = pageSize;

            if (!isValidPageSize(pageSize)) {
                info.validation = "ANDROID! magic found, but legacy page_size is invalid or unsupported.";
                return;
            }

            long minimumHeader = headerVersion == 0
                    ? LEGACY_HEADER_SIZE_V0
                    : (headerVersion == 1
                        ? LEGACY_HEADER_SIZE_V1
                        : LEGACY_HEADER_SIZE_V2);

            if (input.length() < minimumHeader) {
                info.validation = "File is shorter than the expected legacy header structure.";
                return;
            }

            if (headerVersion >= 1) {
                info.recoveryDtboSize = u32(input, 1632);
                long declaredHeaderSize = u32(input, 1644);
                long expectedLegacyHeader = headerVersion == 1
                        ? LEGACY_HEADER_SIZE_V1 : LEGACY_HEADER_SIZE_V2;
                if (declaredHeaderSize != expectedLegacyHeader) {
                    info.validation = "Legacy header_size field does not match the expected structure.";
                    return;
                }
            }
            if (headerVersion >= 2) {
                info.dtbSize = u32(input, 1648);
            }

            long expectedMinimum = calculateLegacyMinimum(
                    pageSize, minimumHeader, kernelSize, ramdiskSize,
                    secondSize, info.recoveryDtboSize, info.dtbSize);

            if (expectedMinimum < 0 || expectedMinimum > input.length()) {
                info.validation = "Header fields point beyond the available file size; image may be truncated or malformed.";
                return;
            }

            info.validation = "Legacy header structure and declared component bounds are plausible. This is not a cryptographic or device compatibility validation.";
        } else {
            info.format = "Modern Android boot image (header v" + headerVersion + ")";

            long expectedHeader = headerVersion == 3
                    ? V3_HEADER_SIZE : V4_HEADER_SIZE;

            if (input.length() < expectedHeader) {
                info.validation = "File is shorter than the expected modern header structure.";
                return;
            }

            long declaredHeaderSize = u32(input, 20);
            if (declaredHeaderSize != expectedHeader) {
                info.validation = "Header size field does not match the expected structure for this header version.";
                return;
            }

            info.pageSize = 4096L;
            if (headerVersion == 4) {
                info.signatureSize = u32(input, 1580);
            }

            byte[] commandLine = readBytes(input, 44, 1536);
            info.cmdline = trimAscii(commandLine);

            long minimum = safeAdd(expectedHeader, kernelSize);
            minimum = safeAdd(minimum, ramdiskSize);
            if (minimum < 0 || minimum > input.length()) {
                info.validation = "Declared kernel/ramdisk sizes exceed the available image length.";
                return;
            }

            if (headerVersion == 4
                    && safeAdd(minimum, info.signatureSize) > input.length()) {
                info.validation = "Declared v4 boot signature size exceeds the available image length.";
                return;
            }

            info.validation = "Modern header fields and declared component bounds are plausible. This is not a cryptographic or device compatibility validation.";
        }
    }

    private static void parseVendorBootImage(
            RandomAccessFile input, BootImageInfo info) throws Exception {
        info.recognized = true;
        info.vendorBootImage = true;
        info.magic = "VNDRBOOT";
        info.format = "Android vendor boot image";

        if (input.length() < 2112L) {
            info.validation = "VNDRBOOT magic found, but the file is shorter than a vendor boot v3 header.";
            return;
        }

        long version = u32(input, 8);
        info.headerVersion = (int) version;
        if (version != 3 && version != 4) {
            info.validation = "Unsupported vendor boot header version. This inspector supports versions 3 and 4.";
            return;
        }

        info.pageSize = u32(input, 12);
        info.vendorRamdiskSize = u32(input, 24);
        long declaredHeaderSize = u32(input, 2096);
        info.dtbSize = u32(input, 2100);
        info.dtbAddress = u64(input, 2104);

        long expectedHeader = version == 3 ? 2112L : 2128L;
        if (version == 4 && input.length() < expectedHeader) {
            info.validation = "Vendor boot v4 header is truncated.";
            return;
        }

        if (!isValidPageSize(info.pageSize)) {
            info.validation = "Vendor boot page_size is invalid or unsupported.";
            return;
        }

        if (declaredHeaderSize != expectedHeader) {
            info.validation = "Vendor boot header_size field does not match the expected version structure.";
            return;
        }

        if (version == 4) {
            info.vendorRamdiskTableSize = u32(input, 2112);
            info.vendorRamdiskTableEntryCount = u32(input, 2116);
            long entrySize = u32(input, 2120);
            info.bootconfigSize = u32(input, 2124);

            if (info.vendorRamdiskTableEntryCount > 0 && entrySize == 0) {
                info.validation = "Vendor ramdisk table declares entries but has a zero entry size.";
                return;
            }
            long requiredTableBytes = safeMultiply(
                    info.vendorRamdiskTableEntryCount, entrySize);
            if (requiredTableBytes < 0
                    || requiredTableBytes > info.vendorRamdiskTableSize) {
                info.validation = "Vendor ramdisk table entry count and entry size exceed the declared table size.";
                return;
            }
        }

        long required = safeAdd(expectedHeader, info.vendorRamdiskSize);
        required = safeAdd(required, info.dtbSize);
        required = safeAdd(required, info.vendorRamdiskTableSize);
        required = safeAdd(required, info.bootconfigSize);

        if (required < 0 || required > input.length()) {
            info.validation = "Declared vendor ramdisk, DTB, table or bootconfig sizes exceed the available file length.";
            return;
        }

        byte[] commandLine = readBytes(input, 28, 2048);
        info.cmdline = trimAscii(commandLine);
        info.validation = "Vendor boot header fields and declared component bounds are plausible. This is not a cryptographic or device compatibility validation.";
    }

    private static void parseVbmeta(
            RandomAccessFile input, BootImageInfo info) throws Exception {
        info.recognized = true;
        info.format = "Android Verified Boot vbmeta image";
        info.avbStatus = "VBMeta header marker detected; signature not verified";

        if (input.length() < 256L) {
            info.validation = "AVB0 magic found, but the file is shorter than the fixed 256-byte vbmeta header.";
            return;
        }

        long requiredMajor = beU32(input, 4);
        long requiredMinor = beU32(input, 8);
        long authSize = beU64(input, 12);
        long auxSize = beU64(input, 20);
        long algorithm = beU32(input, 28);
        long hashOffset = beU64(input, 32);
        long hashSize = beU64(input, 40);
        long signatureOffset = beU64(input, 48);
        long signatureSize = beU64(input, 56);
        long publicKeyOffset = beU64(input, 64);
        long publicKeySize = beU64(input, 72);
        long metadataOffset = beU64(input, 80);
        long metadataSize = beU64(input, 88);
        long descriptorsOffset = beU64(input, 96);
        long descriptorsSize = beU64(input, 104);

        info.avbRequiredVersion = requiredMajor + "." + requiredMinor;
        info.avbAuthBlockSize = authSize;
        info.avbAuxBlockSize = auxSize;
        info.avbAlgorithm = avbAlgorithmName(algorithm);
        info.avbRollbackIndex = beU64(input, 112);
        info.avbFlags = beU32(input, 120);
        info.avbRollbackIndexLocation = beU32(input, 124);
        info.avbHashSize = hashSize;
        info.avbSignatureSize = signatureSize;
        info.avbPublicKeySize = publicKeySize;
        info.avbPublicKeyMetadataSize = metadataSize;
        info.avbDescriptorsSize = descriptorsSize;
        info.avbReleaseString = trimAscii(readBytes(input, 128, 48));
        info.vbmetaHeaderParsed = true;

        long authEnd = safeAdd(256L, authSize);
        long auxStart = authEnd < 0 ? -1 : authEnd;
        long auxEnd = auxStart < 0 ? -1 : safeAdd(auxStart, auxSize);
        if (authSize < 0 || auxSize < 0 || authEnd < 0
                || auxEnd < 0 || auxEnd > input.length()) {
            info.validation = "VBMeta header decoded, but authentication/auxiliary block sizes exceed the file or unsigned 64-bit values are unsupported.";
            return;
        }

        if (!rangeWithin(authSize, hashOffset, hashSize)
                || !rangeWithin(authSize, signatureOffset, signatureSize)
                || !rangeWithin(auxSize, publicKeyOffset, publicKeySize)
                || !rangeWithin(auxSize, metadataOffset, metadataSize)
                || !rangeWithin(auxSize, descriptorsOffset, descriptorsSize)) {
            info.validation = "VBMeta header decoded, but one or more metadata offset/size pairs exceed their declared block.";
            return;
        }

        info.validation = "VBMeta fixed header, block lengths and metadata ranges are structurally plausible. Cryptographic signatures, descriptor contents and rollback policy are not verified.";
    }

    private static boolean rangeWithin(long blockSize, long offset, long size) {
        if (blockSize < 0 || offset < 0 || size < 0) {
            return false;
        }
        long end = safeAdd(offset, size);
        return end >= 0 && end <= blockSize;
    }

    private static String avbAlgorithmName(long id) {
        switch ((int) id) {
            case 0: return "0 - NONE";
            case 1: return "1 - SHA256_RSA2048";
            case 2: return "2 - SHA256_RSA4096";
            case 3: return "3 - SHA256_RSA8192";
            case 4: return "4 - SHA512_RSA2048";
            case 5: return "5 - SHA512_RSA4096";
            case 6: return "6 - SHA512_RSA8192";
            default: return "Unknown (" + id + ")";
        }
    }

    private static long beU32(RandomAccessFile input, long offset)
            throws Exception {
        input.seek(offset);
        int b0 = input.read();
        int b1 = input.read();
        int b2 = input.read();
        int b3 = input.read();
        if ((b0 | b1 | b2 | b3) < 0) {
            throw new java.io.EOFException("Unexpected end of vbmeta header.");
        }
        return ((long) b0 << 24)
                | ((long) b1 << 16)
                | ((long) b2 << 8)
                | (long) b3;
    }

    private static long beU64(RandomAccessFile input, long offset)
            throws Exception {
        input.seek(offset);
        int b0 = input.read();
        if (b0 < 0) {
            throw new java.io.EOFException("Unexpected end of vbmeta header.");
        }
        if (b0 >= 128) {
            return -1L;
        }
        long value = b0;
        for (int i = 1; i < 8; i++) {
            int next = input.read();
            if (next < 0) {
                throw new java.io.EOFException("Unexpected end of vbmeta header.");
            }
            value = (value << 8) | (long) next;
        }
        return value;
    }

    private static long u64(RandomAccessFile input, long offset)
            throws Exception {
        long low = u32(input, offset);
        long high = u32(input, offset + 4);
        return low | (high << 32);
    }

    private static long calculateLegacyMinimum(
            long pageSize,
            long headerSize,
            long kernel,
            long ramdisk,
            long second,
            long recoveryDtbo,
            long dtb) {

        long total = align(headerSize, pageSize);
        total = safeAdd(total, align(kernel, pageSize));
        total = safeAdd(total, align(ramdisk, pageSize));
        total = safeAdd(total, align(second, pageSize));
        if (recoveryDtbo > 0) {
            total = safeAdd(total, align(recoveryDtbo, pageSize));
        }
        if (dtb > 0) {
            total = safeAdd(total, align(dtb, pageSize));
        }
        return total;
    }

    private static long align(long value, long page) {
        if (value < 0 || page <= 0 || value > Long.MAX_VALUE - page) {
            return -1;
        }
        if (value == 0) {
            return 0;
        }
        return ((value + page - 1) / page) * page;
    }

    private static long safeAdd(long a, long b) {
        if (a < 0 || b < 0 || a > Long.MAX_VALUE - b) {
            return -1;
        }
        return a + b;
    }

    private static long safeMultiply(long a, long b) {
        if (a < 0 || b < 0) {
            return -1;
        }
        if (a != 0 && b > Long.MAX_VALUE / a) {
            return -1;
        }
        return a * b;
    }

    private static boolean isValidPageSize(long value) {
        return value >= 512 && value <= 65536
                && (value & (value - 1)) == 0;
    }

    private static long u32(RandomAccessFile input, long offset)
            throws Exception {
        input.seek(offset);
        int b0 = input.read();
        int b1 = input.read();
        int b2 = input.read();
        int b3 = input.read();
        if ((b0 | b1 | b2 | b3) < 0) {
            throw new java.io.EOFException("Unexpected end of boot image header.");
        }
        return ((long) b0)
                | ((long) b1 << 8)
                | ((long) b2 << 16)
                | ((long) b3 << 24);
    }

    private static byte[] readBytes(
            RandomAccessFile input, long offset, int length)
            throws Exception {
        byte[] bytes = new byte[length];
        input.seek(offset);
        input.readFully(bytes);
        return bytes;
    }

    private static boolean startsWith(byte[] data, String value) {
        byte[] expected = value.getBytes();
        if (data.length < expected.length) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            if (data[i] != expected[i]) {
                return false;
            }
        }
        return true;
    }

    private static String trimAscii(byte[] bytes) {
        int end = bytes.length;
        while (end > 0 && (bytes[end - 1] == 0 || bytes[end - 1] == 32)) {
            end--;
        }
        String value = new String(bytes, 0, end);
        return value.length() == 0 ? "(empty)" : value;
    }

    private static String decodeOsVersion(long value) {
        int major = (int) ((value >> 25) & 0x7f);
        int minor = (int) ((value >> 18) & 0x7f);
        int patch = (int) ((value >> 11) & 0x7f);
        if (major == 0 && minor == 0 && patch == 0) {
            return "Not encoded";
        }
        return major + "." + minor + "." + patch;
    }

    private static String decodeSecurityPatch(long value) {
        int year = (int) ((value >> 4) & 0x7f);
        int month = (int) (value & 0x0f);
        if (year == 0 || month < 1 || month > 12) {
            return "Not encoded";
        }
        return (2000 + year) + "-" + String.format(Locale.US, "%02d", month);
    }

    private static boolean inspectAvbFooter(RandomAccessFile input) {
        try {
            long length = input.length();
            if (length < 64) {
                return false;
            }
            byte[] footerMagic = readBytes(input, length - 64, 4);
            return startsWith(footerMagic, "AVBf");
        } catch (Exception ignored) {
            return false;
        }
    }
}
