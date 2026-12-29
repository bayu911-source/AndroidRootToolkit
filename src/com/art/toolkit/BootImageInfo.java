package com.art.toolkit;

public class BootImageInfo {
    public boolean recognized;
    public String format;
    public String magic;
    public int headerVersion = -1;
    public long fileSize;
    public long kernelSize;
    public long ramdiskSize;
    public long secondSize;
    public long recoveryDtboSize;
    public long dtbSize;
    public long signatureSize;
    public long vendorRamdiskSize;
    public long vendorRamdiskTableSize;
    public long vendorRamdiskTableEntryCount;
    public long bootconfigSize;
    public long dtbAddress;
    public boolean vendorBootImage;
    public long pageSize;
    public long osVersionRaw;
    public String osVersion;
    public String securityPatch;
    public String cmdline;
    public String validation;
    public String avbStatus;
    public String warning;
}
