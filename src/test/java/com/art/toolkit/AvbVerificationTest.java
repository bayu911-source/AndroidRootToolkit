package com.art.toolkit;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;

import static org.junit.Assert.assertTrue;

public class AvbVerificationTest {

    @Test
    public void verifiesSyntheticSha256VbmetaDigestAndRsaSignature()
            throws Exception {
        BootImageInfo info = inspect(createSignedVbmeta("SHA-256", 1));
        assertTrue(info.avbDigestVerification, info.avbDigestVerification.startsWith("MATCH:"));
        assertTrue(info.avbSignatureAssessment,
                info.avbSignatureAssessment.startsWith("VALID:"));
    }

    @Test
    public void verifiesSyntheticSha512VbmetaDigestAndRsaSignature()
            throws Exception {
        BootImageInfo info = inspect(createSignedVbmeta("SHA-512", 4));
        assertTrue(info.avbDigestVerification, info.avbDigestVerification.startsWith("MATCH:"));
        assertTrue(info.avbSignatureAssessment,
                info.avbSignatureAssessment.startsWith("VALID:"));
    }

    @Test
    public void detectsModifiedAuxiliaryBlockAndSkipsRsaVerification()
            throws Exception {
        byte[] image = createSignedVbmeta("SHA-256", 1);
        image[image.length - 1] ^= 0x01;

        BootImageInfo info = inspect(image);
        assertTrue(info.avbDigestVerification,
                info.avbDigestVerification.startsWith("MISMATCH:"));
        assertTrue(info.avbSignatureAssessment,
                info.avbSignatureAssessment.startsWith("NOT VERIFIED:"));
    }

    @Test
    public void rejectsModifiedRsaSignatureWhenDigestStillMatches()
            throws Exception {
        byte[] image = createSignedVbmeta("SHA-256", 1);
        image[256 + 32] ^= 0x01;

        BootImageInfo info = inspect(image);
        assertTrue(info.avbDigestVerification,
                info.avbDigestVerification.startsWith("MATCH:"));
        assertTrue(info.avbSignatureAssessment,
                info.avbSignatureAssessment.startsWith("INVALID:"));
    }

    private BootImageInfo inspect(byte[] image) throws Exception {
        File file = File.createTempFile("art-vbmeta-test-", ".img");
        FileOutputStream output = new FileOutputStream(file);
        try {
            output.write(image);
        } finally {
            output.close();
        }
        try {
            BootImageInfo info = BootImageInspector.inspectFile(file);
            assertTrue(info.vbmetaHeaderParsed);
            return info;
        } finally {
            file.delete();
        }
    }

    private byte[] createSignedVbmeta(String hashName, int algorithm)
            throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        RSAPublicKey publicKey = (RSAPublicKey) pair.getPublic();

        int modulusSize = 256;
        int digestSize = hashName.equals("SHA-256") ? 32 : 64;
        int publicKeySize = 8 + (2 * modulusSize);
        int authSize = digestSize + modulusSize;
        int auxSize = publicKeySize;

        byte[] header = new byte[256];
        System.arraycopy("AVB0".getBytes("US-ASCII"), 0, header, 0, 4);
        putBe32(header, 4, 1);
        putBe32(header, 8, 0);
        putBe64(header, 12, authSize);
        putBe64(header, 20, auxSize);
        putBe32(header, 28, algorithm);
        putBe64(header, 32, 0);
        putBe64(header, 40, digestSize);
        putBe64(header, 48, digestSize);
        putBe64(header, 56, modulusSize);
        putBe64(header, 64, 0);
        putBe64(header, 72, publicKeySize);
        putBe64(header, 80, publicKeySize);
        putBe64(header, 88, 0);
        putBe64(header, 96, publicKeySize);
        putBe64(header, 104, 0);

        byte[] aux = new byte[auxSize];
        putBe32(aux, 0, 2048);
        byte[] modulus = toFixedLength(publicKey.getModulus().toByteArray(),
                modulusSize);
        System.arraycopy(modulus, 0, aux, 8, modulusSize);
        // The AVB RR field is not used by this inspector's RSA verifier.
        // It remains part of the correctly sized synthetic key blob.

        MessageDigest digest = MessageDigest.getInstance(hashName);
        digest.update(header);
        digest.update(aux);
        byte[] hash = digest.digest();

        Signature signer = Signature.getInstance(
                hashName.replace("-", "") + "withRSA");
        signer.initSign(pair.getPrivate());
        signer.update(header);
        signer.update(aux);
        byte[] signature = signer.sign();

        byte[] image = new byte[256 + authSize + auxSize];
        System.arraycopy(header, 0, image, 0, header.length);
        System.arraycopy(hash, 0, image, 256, hash.length);
        System.arraycopy(signature, 0, image, 256 + digestSize, signature.length);
        System.arraycopy(aux, 0, image, 256 + authSize, aux.length);
        return image;
    }

    private byte[] toFixedLength(byte[] value, int length) {
        byte[] result = new byte[length];
        int sourceOffset = Math.max(0, value.length - length);
        int copyLength = Math.min(value.length, length);
        System.arraycopy(value, sourceOffset, result, length - copyLength,
                copyLength);
        return result;
    }

    private void putBe32(byte[] bytes, int offset, int value) {
        bytes[offset] = (byte) ((value >>> 24) & 0xff);
        bytes[offset + 1] = (byte) ((value >>> 16) & 0xff);
        bytes[offset + 2] = (byte) ((value >>> 8) & 0xff);
        bytes[offset + 3] = (byte) (value & 0xff);
    }

    private void putBe64(byte[] bytes, int offset, long value) {
        for (int i = 7; i >= 0; i--) {
            bytes[offset + (7 - i)] = (byte) ((value >>> (i * 8)) & 0xff);
        }
    }
}
