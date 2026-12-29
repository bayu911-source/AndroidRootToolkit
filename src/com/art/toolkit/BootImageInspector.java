package com.art.toolkit;

import android.content.Context;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.math.BigInteger;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.Signature;
import java.security.spec.RSAPublicKeySpec;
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

        try {
            parseAvbDescriptors(input, info, auxStart, descriptorsOffset, descriptorsSize);
        } catch (Exception descriptorError) {
            info.avbDescriptorSummary = "Descriptor parsing failed: "
                    + String.valueOf(descriptorError.getMessage());
        }
        inspectAvbDigestAndKey(input, info, authSize, auxStart,
                algorithm, hashOffset, hashSize, signatureOffset,
                signatureSize, publicKeyOffset, publicKeySize,
                metadataOffset, metadataSize);
        info.validation = "VBMeta structure, digest and embedded-key RSA signature were assessed where supported. A valid signature does not establish trust in the embedded key or verify partition contents.";
    }

    private static void inspectAvbDigestAndKey(
            RandomAccessFile input,
            BootImageInfo info,
            long authSize,
            long auxStart,
            long algorithm,
            long hashOffset,
            long hashSize,
            long signatureOffset,
            long signatureSize,
            long publicKeyOffset,
            long publicKeySize,
            long metadataOffset,
            long metadataSize) throws Exception {
        String hashName = null;
        int expectedDigestSize = 0;
        int expectedKeyBits = 0;

        switch ((int) algorithm) {
            case 0:
                info.avbDigestVerification = (hashSize == 0 && signatureSize == 0)
                        ? "Algorithm NONE: vbmeta is unsigned; no digest verification is applicable."
                        : "INCONSISTENT: algorithm NONE should not declare hash or signature data.";
                info.avbSignatureAssessment = "No signature algorithm is selected; no RSA signature verification is applicable.";
                break;
            case 1:
                hashName = "SHA-256";
                expectedDigestSize = 32;
                expectedKeyBits = 2048;
                break;
            case 2:
                hashName = "SHA-256";
                expectedDigestSize = 32;
                expectedKeyBits = 4096;
                break;
            case 3:
                hashName = "SHA-256";
                expectedDigestSize = 32;
                expectedKeyBits = 8192;
                break;
            case 4:
                hashName = "SHA-512";
                expectedDigestSize = 64;
                expectedKeyBits = 2048;
                break;
            case 5:
                hashName = "SHA-512";
                expectedDigestSize = 64;
                expectedKeyBits = 4096;
                break;
            case 6:
                hashName = "SHA-512";
                expectedDigestSize = 64;
                expectedKeyBits = 8192;
                break;
            default:
                info.avbDigestVerification = "Unsupported AVB algorithm; digest not checked.";
                info.avbSignatureAssessment = "Unsupported AVB algorithm; signature not assessed.";
        }

        if (hashName != null) {
            if (hashSize != expectedDigestSize) {
                info.avbDigestVerification = "INVALID: stored digest length does not match " + hashName + ".";
                info.avbSignatureAssessment = "UNVERIFIABLE: stored digest length is invalid.";
            } else {
                MessageDigest digest = MessageDigest.getInstance(hashName);
                digest.update(readBytes(input, 0, 256));
                updateDigestFromFile(digest, input, auxStart, info.avbAuxBlockSize);
                byte[] calculated = digest.digest();
                byte[] stored = readBytes(input, 256L + hashOffset,
                        expectedDigestSize);
                info.avbDigestVerification = constantTimeEquals(calculated, stored)
                        ? "MATCH: calculated " + hashName + " digest matches the stored vbmeta digest."
                        : "MISMATCH: calculated " + hashName + " digest does not match the stored vbmeta digest.";

                if (signatureSize != expectedKeyBits / 8) {
                    info.avbSignatureAssessment = "UNVERIFIABLE: signature length does not match the RSA key size expected by " + info.avbAlgorithm + ".";
                } else if (!info.avbDigestVerification.startsWith("MATCH:")) {
                    info.avbSignatureAssessment = "NOT VERIFIED: digest mismatch; RSA signature verification was skipped.";
                } else {
                    info.avbSignatureAssessment = verifyAvbRsaSignature(
                            input, auxStart, info.avbAuxBlockSize,
                            signatureOffset, signatureSize,
                            publicKeyOffset, publicKeySize,
                            expectedKeyBits, hashName);
                }
            }
        }

        inspectAvbPublicKey(input, info, auxStart, publicKeyOffset,
                publicKeySize, expectedKeyBits);
        long metadataAbsolute = safeAdd(auxStart, metadataOffset);
        if (metadataAbsolute < 0) {
            throw new java.io.IOException("Public key metadata offset overflow.");
        }
        info.avbPublicKeyMetadataPreview = hexPreview(
                input, metadataAbsolute, metadataSize, 48);
    }

    /**
     * Verifies the AVB PKCS#1 v1.5 signature over the vbmeta header and
     * auxiliary block using the RSA key embedded in the same vbmeta image.
     * A successful result is a cryptographic match only; it does not establish
     * that the embedded key is trusted by the device or user.
     */
    private static String verifyAvbRsaSignature(
            RandomAccessFile input,
            long auxStart,
            long auxSize,
            long signatureOffset,
            long signatureSize,
            long publicKeyOffset,
            long publicKeySize,
            int expectedBits,
            String hashName) {
        try {
            long keyAbsolute = safeAdd(auxStart, publicKeyOffset);
            if (keyAbsolute < 0 || publicKeySize < 8L) {
                return "UNVERIFIABLE: embedded AVB RSA public key is missing or truncated.";
            }

            long bits = beU32(input, keyAbsolute);
            long modulusBytesLong = bits / 8L;
            long expectedBlobSize = safeAdd(8L,
                    safeMultiply(2L, modulusBytesLong));
            if (bits != expectedBits || expectedBlobSize != publicKeySize
                    || modulusBytesLong <= 0 || modulusBytesLong > 1024L) {
                return "UNVERIFIABLE: embedded RSA key structure or modulus size is inconsistent with the selected AVB algorithm.";
            }

            byte[] modulusBytes = readBytes(input, keyAbsolute + 8L,
                    (int) modulusBytesLong);
            BigInteger modulus = new BigInteger(1, modulusBytes);
            if (modulus.bitLength() != expectedBits || !modulus.testBit(0)) {
                return "UNVERIFIABLE: embedded RSA modulus is malformed.";
            }

            BigInteger exponent = BigInteger.valueOf(65537L);
            java.security.PublicKey publicKey = KeyFactory.getInstance("RSA")
                    .generatePublic(new RSAPublicKeySpec(modulus, exponent));

            long signatureAbsolute = safeAdd(256L, signatureOffset);
            if (signatureAbsolute < 0 || signatureSize != modulusBytesLong) {
                return "UNVERIFIABLE: signature range or length is inconsistent.";
            }
            byte[] signatureBytes = readBytes(input, signatureAbsolute,
                    (int) signatureSize);

            String jcaAlgorithm = hashName.replace("-", "") + "withRSA";
            Signature verifier = Signature.getInstance(jcaAlgorithm);
            verifier.initVerify(publicKey);
            verifier.update(readBytes(input, 0, 256));
            updateSignatureFromFile(verifier, input, auxStart, auxSize);

            return verifier.verify(signatureBytes)
                    ? "VALID: RSA PKCS#1 v1.5 signature matches the embedded public key. Key trust is NOT established."
                    : "INVALID: RSA signature does not match the embedded public key.";
        } catch (Exception verificationError) {
            return "UNVERIFIABLE: RSA verification could not be completed ("
                    + verificationError.getClass().getSimpleName() + ").";
        }
    }

    private static void updateSignatureFromFile(
            Signature verifier, RandomAccessFile input,
            long offset, long length) throws Exception {
        long end = safeAdd(offset, length);
        if (offset < 0 || length < 0 || end < 0 || end > input.length()) {
            throw new java.io.IOException("Signature input range is outside the vbmeta file.");
        }
        input.seek(offset);
        byte[] buffer = new byte[16384];
        long remaining = length;
        while (remaining > 0) {
            int wanted = (int) Math.min(buffer.length, remaining);
            int count = input.read(buffer, 0, wanted);
            if (count < 0) {
                throw new java.io.EOFException("Unexpected end of auxiliary block during signature verification.");
            }
            verifier.update(buffer, 0, count);
            remaining -= count;
        }
    }

    private static void updateDigestFromFile(
            MessageDigest digest, RandomAccessFile input,
            long offset, long length) throws Exception {
        long end = safeAdd(offset, length);
        if (offset < 0 || length < 0 || end < 0 || end > input.length()) {
            throw new java.io.IOException("Digest input range is outside the vbmeta file.");
        }
        input.seek(offset);
        byte[] buffer = new byte[16384];
        long remaining = length;
        while (remaining > 0) {
            int wanted = (int) Math.min(buffer.length, remaining);
            int count = input.read(buffer, 0, wanted);
            if (count < 0) {
                throw new java.io.EOFException("Unexpected end of auxiliary block during digest calculation.");
            }
            digest.update(buffer, 0, count);
            remaining -= count;
        }
    }

    private static boolean constantTimeEquals(byte[] first, byte[] second) {
        if (first == null || second == null || first.length != second.length) {
            return false;
        }
        int difference = 0;
        for (int i = 0; i < first.length; i++) {
            difference |= first[i] ^ second[i];
        }
        return difference == 0;
    }

    private static void inspectAvbPublicKey(
            RandomAccessFile input,
            BootImageInfo info,
            long auxStart,
            long keyOffset,
            long keySize,
            int expectedBits) throws Exception {
        if (keySize == 0 && expectedBits == 0) {
            info.avbPublicKeyAssessment = "No embedded RSA key is expected for algorithm NONE or an unsupported algorithm.";
            return;
        }
        if (keySize < 8L) {
            info.avbPublicKeyAssessment = "Missing or truncated AVB RSA public key.";
            return;
        }
        long absolute = safeAdd(auxStart, keyOffset);
        long bits = beU32(input, absolute);
        long modulusBytes = bits / 8L;
        long expectedSize = safeAdd(8L, safeMultiply(2L, modulusBytes));
        if ((bits != 2048 && bits != 4096 && bits != 8192)
                || (bits % 8L) != 0 || expectedSize != keySize) {
            info.avbPublicKeyAssessment = "INVALID: embedded public-key structure or modulus length is inconsistent.";
            return;
        }
        if (expectedBits > 0 && bits != expectedBits) {
            info.avbPublicKeyAssessment = "INCONSISTENT: key modulus is " + bits
                    + " bits, but selected algorithm expects " + expectedBits + " bits.";
        } else {
            info.avbPublicKeyAssessment = "RSA public-key structure is plausible (" + bits
                    + " bits, exponent 65537 by AVB format). Key trust is not established.";
        }
        MessageDigest fingerprint = MessageDigest.getInstance("SHA-256");
        updateDigestFromFile(fingerprint, input, absolute, keySize);
        info.avbPublicKeyFingerprint = toHex(fingerprint.digest());
    }

    private static String hexPreview(
            RandomAccessFile input, long offset, long length, int maxBytes)
            throws Exception {
        if (length == 0) {
            return "(none)";
        }
        int count = (int) Math.min(length, (long) maxBytes);
        byte[] bytes = readBytes(input, offset, count);
        String value = toHex(bytes);
        return length > count ? value + "... (" + length + " bytes total)" : value;
    }

    private static String toHex(byte[] bytes) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < bytes.length; i++) {
            result.append(String.format(Locale.US, "%02x", bytes[i] & 0xff));
        }
        return result.toString();
    }

    private static void parseAvbDescriptors(
            RandomAccessFile input,
            BootImageInfo info,
            long auxStart,
            long descriptorsOffset,
            long descriptorsSize) throws Exception {
        long cursor = 0;
        long count = 0;
        StringBuilder summary = new StringBuilder();

        while (cursor < descriptorsSize) {
            long remaining = descriptorsSize - cursor;
            if (remaining < 16L) {
                throw new java.io.IOException("AVB descriptor area ends with an incomplete descriptor header.");
            }

            long absolute = safeAdd(auxStart, safeAdd(descriptorsOffset, cursor));
            if (absolute < 0) {
                throw new java.io.IOException("AVB descriptor offset overflow.");
            }
            long tag = beU64(input, absolute);
            long following = beU64(input, absolute + 8);
            if (following < 0 || (following & 7L) != 0) {
                throw new java.io.IOException("AVB descriptor has an invalid or unsupported length.");
            }
            long total = safeAdd(16L, following);
            if (total < 16L || total > remaining) {
                throw new java.io.IOException("AVB descriptor length exceeds the descriptor block.");
            }

            String detail = describeAvbDescriptor(input, absolute, tag, following);
            count++;
            if (count <= 20) {
                if (summary.length() > 0) {
                    summary.append("\n");
                }
                summary.append(count).append(". ").append(detail);
            }
            cursor = safeAdd(cursor, total);
            if (cursor < 0) {
                throw new java.io.IOException("AVB descriptor cursor overflow.");
            }
        }

        info.avbDescriptorCount = count;
        if (count > 20) {
            summary.append("\n... and ").append(count - 20).append(" more descriptor(s).");
        }
        info.avbDescriptorSummary = count == 0
                ? "No descriptors present."
                : summary.toString();
    }

    private static String describeAvbDescriptor(
            RandomAccessFile input, long offset, long tag, long following)
            throws Exception {
        String type;
        long fixedSize;
        if (tag == 0) {
            type = "Property";
            fixedSize = 32L;
        } else if (tag == 1) {
            type = "Hashtree";
            fixedSize = 180L;
        } else if (tag == 2) {
            type = "Hash";
            fixedSize = 132L;
        } else if (tag == 3) {
            type = "Kernel command line";
            fixedSize = 24L;
        } else if (tag == 4) {
            type = "Chain partition";
            fixedSize = 92L;
        } else {
            return "Unknown descriptor (tag " + tag + "), " + following + " bytes";
        }

        if (following < fixedSize - 16L) {
            throw new java.io.IOException(type + " descriptor is shorter than its fixed structure.");
        }

        if (tag == 0) {
            long keyLength = beU64(input, offset + 16);
            long valueLength = beU64(input, offset + 24);
            long needed = safeAdd(2L, safeAdd(keyLength, valueLength));
            if (needed < 0 || needed > following - 16L) {
                throw new java.io.IOException("Property descriptor key/value lengths exceed its payload.");
            }
            String key = readUtf8(input, offset + 32, keyLength, 96);
            long valueOffset = safeAdd(offset + 32, safeAdd(keyLength, 1L));
            String value = readUtf8(input, valueOffset, valueLength, 120);
            return type + ": " + key + " = " + value;
        }

        if (tag == 1) {
            long imageSize = beU64(input, offset + 20);
            long treeSize = beU64(input, offset + 36);
            long dataBlock = beU32(input, offset + 44);
            long hashBlock = beU32(input, offset + 48);
            long partitionLength = beU32(input, offset + 104);
            long saltLength = beU32(input, offset + 108);
            long digestLength = beU32(input, offset + 112);
            long needed = safeAdd(partitionLength,
                    safeAdd(saltLength, digestLength));
            if (needed < 0 || needed > following - 164L) {
                throw new java.io.IOException("Hashtree descriptor variable fields exceed its payload.");
            }
            String algorithm = trimAscii(readBytes(input, offset + 72, 32));
            String partition = readUtf8(input, offset + 180, partitionLength, 96);
            return type + ": " + partition + ", " + algorithm
                    + ", image " + imageSize + " B, tree " + treeSize
                    + " B, blocks " + dataBlock + "/" + hashBlock;
        }

        if (tag == 2) {
            long imageSize = beU64(input, offset + 16);
            String algorithm = trimAscii(readBytes(input, offset + 24, 32));
            long partitionLength = beU32(input, offset + 56);
            long saltLength = beU32(input, offset + 60);
            long digestLength = beU32(input, offset + 64);
            long needed = safeAdd(partitionLength,
                    safeAdd(saltLength, digestLength));
            if (needed < 0 || needed > following - 116L) {
                throw new java.io.IOException("Hash descriptor variable fields exceed its payload.");
            }
            String partition = readUtf8(input, offset + 132, partitionLength, 96);
            return type + ": " + partition + ", " + algorithm
                    + ", image " + imageSize + " B, salt " + saltLength
                    + " B, digest " + digestLength + " B";
        }

        if (tag == 3) {
            long flags = beU32(input, offset + 16);
            long commandLength = beU32(input, offset + 20);
            if (commandLength > following - 8L) {
                throw new java.io.IOException("Kernel command-line descriptor length exceeds its payload.");
            }
            String command = readUtf8(input, offset + 24, commandLength, 160);
            return type + ": flags 0x" + Long.toHexString(flags) + ", " + command;
        }

        long rollbackLocation = beU32(input, offset + 16);
        long partitionLength = beU32(input, offset + 20);
        long publicKeyLength = beU32(input, offset + 24);
        long flags = beU32(input, offset + 28);
        long needed = safeAdd(partitionLength, publicKeyLength);
        if (needed < 0 || needed > following - 76L) {
            throw new java.io.IOException("Chain partition descriptor fields exceed its payload.");
        }
        String partition = readUtf8(input, offset + 92, partitionLength, 96);
        return type + ": " + partition + ", rollback location "
                + rollbackLocation + ", public key " + publicKeyLength
                + " B, flags 0x" + Long.toHexString(flags);
    }

    private static String readUtf8(
            RandomAccessFile input, long offset, long length, int maxChars)
            throws Exception {
        if (length < 0 || length > 1048576L) {
            throw new java.io.IOException("AVB descriptor string length is invalid or too large.");
        }
        int readLength = (int) Math.min(length, (long) maxChars);
        if (readLength == 0) {
            return "(empty)";
        }
        byte[] bytes = readBytes(input, offset, readLength);
        String value = new String(bytes, "UTF-8");
        if (length > readLength) {
            value += "...";
        }
        return value.replace('\n', ' ').replace('\r', ' ');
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
