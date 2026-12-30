package com.art.toolkit;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

public class CompatibilityEngineTest {

    @Test
    public void nullDeviceIsNotVerified() {
        CompatibilityEngine.Result result = CompatibilityEngine.analyze(null);
        assertEquals("NOT VERIFIED", result.status);
        assertNotNull(result.nextStep);
    }

    @Test
    public void recognizedOemIsNotDeviceCertification() {
        DeviceInfo device = new DeviceInfo();
        device.manufacturer = "Google";
        device.brand = "google";
        device.model = "Pixel 8";
        device.device = "shiba";
        device.fingerprint = "google/shiba/shiba:14/UP1A/123:user/release-keys";

        CompatibilityEngine.Result result = CompatibilityEngine.analyze(device);

        assertEquals("OEM PROFILE FOUND - DEVICE NOT VERIFIED", result.status);
        assertEquals("google", result.profileId);
        assertNotNull(result.profileNote);
    }

    @Test
    public void missingFingerprintRequiresVerification() {
        DeviceInfo device = new DeviceInfo();
        device.manufacturer = "Google";
        device.brand = "google";
        device.model = "Pixel 8";
        device.device = "shiba";

        CompatibilityEngine.Result result = CompatibilityEngine.analyze(device);

        assertEquals("NEEDS VERIFICATION", result.status);
        assertEquals("Google Pixel", result.profileName);
    }

    @Test
    public void unknownManufacturerDoesNotMatchCatalog() {
        DeviceInfo device = new DeviceInfo();
        device.manufacturer = "Example Corp";
        device.model = "Example One";
        device.device = "example";

        CompatibilityEngine.Result result = CompatibilityEngine.analyze(device);

        assertEquals("OEM PROFILE NOT FOUND", result.status);
        assertNull(result.profileId);
    }
}
