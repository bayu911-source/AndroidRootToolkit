package com.art.toolkit;

/**
 * OEM-level catalog entry. This is not a device-specific root certification.
 */
public class DeviceProfile {
    public final String id;
    public final String displayName;
    public final String[] aliases;
    public final String verificationNote;
    public final boolean deviceSpecificValidation;

    public DeviceProfile(
            String id,
            String displayName,
            String[] aliases,
            String verificationNote,
            boolean deviceSpecificValidation) {
        this.id = id;
        this.displayName = displayName;
        this.aliases = aliases;
        this.verificationNote = verificationNote;
        this.deviceSpecificValidation = deviceSpecificValidation;
    }
}
