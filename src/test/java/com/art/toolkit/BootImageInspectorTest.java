package com.art.toolkit;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BootImageInspectorTest {

    @Test
    public void parsesStructurallyValidV3Header() throws Exception {
        File image = createV3Image(1582, 1, 1, 1580);
        try {
            BootImageInfo info = BootImageInspector.inspectFile(image);
            assertTrue(info.recognized);
            assertEquals(3, info.headerVersion);
            assertEquals(1L, info.kernelSize);
            assertEquals(1L, info.ramdiskSize);
            assertTrue(info.validation.contains("plausible"));
        } finally {
            image.delete();
        }
    }

    @Test
    public void rejectsTruncatedV3Header() throws Exception {
        File image = createV3Image(1579, 0, 0, 1580);
        try {
            BootImageInfo info = BootImageInspector.inspectFile(image);
            assertTrue(info.recognized);
            assertEquals("Modern Android boot image (header v3)", info.format);
            assertTrue(info.validation.contains("shorter than the expected modern header"));
        } finally {
            image.delete();
        }
    }

    @Test
    public void rejectsKernelAndRamdiskSizesBeyondFileLength() throws Exception {
        File image = createV3Image(1581, 10, 1, 1580);
        try {
            BootImageInfo info = BootImageInspector.inspectFile(image);
            assertTrue(info.recognized);
            assertTrue(info.validation.contains("exceed the available image length"));
        } finally {
            image.delete();
        }
    }

    @Test
    public void unknownMagicIsNotRecognizedAsBootImage() throws Exception {
        File image = File.createTempFile("art-unknown-", ".img");
        FileOutputStream output = new FileOutputStream(image);
        try {
            output.write(new byte[] { 'N', 'O', 'P', 'E' });
        } finally {
            output.close();
        }
        try {
            BootImageInfo info = BootImageInspector.inspectFile(image);
            assertFalse(info.recognized);
            assertEquals("Unknown image format", info.format);
        } finally {
            image.delete();
        }
    }

    private File createV3Image(
            int fileLength, int kernelSize, int ramdiskSize, int headerSize)
            throws Exception {
        byte[] bytes = new byte[fileLength];
        byte[] magic = "ANDROID!".getBytes("US-ASCII");
        System.arraycopy(magic, 0, bytes, 0, magic.length);
        putLittleEndian32(bytes, 8, kernelSize);
        putLittleEndian32(bytes, 12, ramdiskSize);
        putLittleEndian32(bytes, 20, headerSize);
        putLittleEndian32(bytes, 40, 3);

        File image = File.createTempFile("art-boot-v3-", ".img");
        FileOutputStream output = new FileOutputStream(image);
        try {
            output.write(bytes);
        } finally {
            output.close();
        }
        return image;
    }

    private void putLittleEndian32(byte[] bytes, int offset, int value) {
        bytes[offset] = (byte) (value & 0xff);
        bytes[offset + 1] = (byte) ((value >>> 8) & 0xff);
        bytes[offset + 2] = (byte) ((value >>> 16) & 0xff);
        bytes[offset + 3] = (byte) ((value >>> 24) & 0xff);
    }
}
