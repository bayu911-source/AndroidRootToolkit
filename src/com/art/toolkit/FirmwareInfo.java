package com.art.toolkit;

import java.util.ArrayList;
import java.util.List;

public class FirmwareInfo {
    public String fileName;
    public String imageType;
    public String containerType;
    public String sha256;
    public long sizeBytes;
    public List<String> imageCandidates = new ArrayList<String>();
    public String assessment;
    public String warning;
    public String otaMetadataStatus;
    public String otaMetadataSummary;
}
