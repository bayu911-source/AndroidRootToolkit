package com.art.toolkit;

/**
 * Device identity reference only. These records are not root compatibility
 * certifications and do not prescribe a modification method.
 */
public class DeviceSpecificProfile {
    public final String id;
    public final String manufacturer;
    public final String modelName;
    public final String codename;
    public final String chipset;
    public final String evidenceLevel;
    public final String note;

    public DeviceSpecificProfile(
            String id,
            String manufacturer,
            String modelName,
            String codename,
            String chipset,
            String evidenceLevel,
            String note) {
        this.id = id;
        this.manufacturer = manufacturer;
        this.modelName = modelName;
        this.codename = codename;
        this.chipset = chipset;
        this.evidenceLevel = evidenceLevel;
        this.note = note;
    }
}
