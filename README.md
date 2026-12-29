# Android Root Toolkit (ART)

A multi-brand Android device information scanner and root-compatibility research assistant, designed to be edited in **AIDE**.

> **Safety scope:** ART is a read-only research assistant. It does not unlock bootloaders, patch images, flash partitions, or grant root. An OEM catalog match or firmware filename is not proof that a particular device can be rooted.

## Version 0.3.0

- Language: Java
- UI: Android XML
- IDE target: AIDE classic Android project
- Package: `com.art.toolkit`
- Minimum Android: 5.0 (API 21)
- Offline OEM catalog: 17 manufacturer families

## Features

### Device Scanner
Reads manufacturer, brand, model, device codename, product, board, hardware, Android version, SDK, security patch, build fingerprint, bootloader string and CPU ABIs.

### Multi-Brand OEM Catalog
Recognizes 17 OEM families: Samsung, Xiaomi/Redmi/POCO, Google Pixel, OnePlus, OPPO, realme, vivo, Infinix, TECNO, Motorola, ASUS, Sony, Nothing, Huawei, HONOR, Lenovo and HMD/Nokia. Family recognition is not device-specific root certification.

### Firmware Analyzer (read-only)
- Select a file using Android Storage Access Framework; no broad storage permission is requested.
- Calculate file size and SHA-256 by streaming the selected file.
- Recognize common image filenames: `boot.img`, `init_boot.img`, `vendor_boot.img`, `recovery.img`, `dtbo.img` and `vbmeta.img`.
- For ZIP archives, inspect central-directory entry names and list matching image candidates plus `payload.bin` without decompressing entries.
- A selected ZIP is temporarily copied into the app's private cache for central-directory inspection, then deleted.
- Does not extract archive entries, patch images, write partitions, or flash data.

**Important:** SHA-256 proves file identity for comparison; it does not prove that a file is authentic or compatible. The current analyzer does not parse Android boot image headers, AVB metadata, sparse image structures, OTA payload contents, or firmware build fingerprints embedded in vendor-specific packages.

## Project layout (AIDE classic Android project)

```
AndroidRootToolkit/
├── AndroidManifest.xml
├── project.properties
├── README.md
├── LICENSE
├── src/com/art/toolkit/
│   ├── MainActivity.java
│   ├── DeviceInfo.java
│   ├── DeviceScanner.java
│   ├── DeviceProfile.java
│   ├── DeviceProfileDatabase.java
│   ├── CompatibilityEngine.java
│   ├── FirmwareInfo.java
│   └── FirmwareAnalyzer.java
└── res/
    ├── layout/activity_main.xml
    └── values/strings.xml
```

## Build with AIDE

1. Download the repository ZIP or clone it to your Android device.
2. Extract it and open the folder containing `AndroidManifest.xml` and `project.properties` in AIDE.
3. Ensure the Android API 28 platform is available in AIDE. If not, change `target=android-28` to an installed platform target.
4. Press **Run**.
5. Tap **SCAN DEVICE** to inspect the phone.
6. Tap **SELECT FIRMWARE FILE** and choose an image or ZIP package. Large files may take time to hash. ZIP analysis temporarily needs enough free app-cache space for a copy of the selected archive.

The file picker uses Android's Storage Access Framework. The app reads only the file selected by the user and does not require broad storage access.

## Compatibility result meanings

- `NOT VERIFIED`: required device identification data is missing.
- `OEM PROFILE NOT FOUND`: manufacturer/brand is not in the offline catalog; this does not mean root is impossible.
- `NEEDS VERIFICATION`: required firmware/device information is incomplete.
- `OEM PROFILE FOUND - DEVICE NOT VERIFIED`: OEM family matched, but model-specific compatibility is not certified.

## Important limitations

The displayed `Build.BOOTLOADER` value is informational and is not a reliable unlocked/locked-state detector. The firmware analyzer uses filenames and hashes only; it does not prove model, region, firmware-build or partition compatibility. A future verified device profile must record exact model code, codename, region/carrier variant, firmware fingerprint, chipset, partition layout, boot image provenance and bootloader policy.

## Safety

- Back up important data before any bootloader or firmware operation.
- Bootloader unlocking commonly wipes user data and may affect warranty or device security.
- Never flash an image unless it is verified for the exact model, codename and firmware build.
- Never use a generic image across different device variants.
- Follow the manufacturer's instructions and applicable local laws.

## Roadmap

1. Device Scanner — implemented
2. OEM compatibility catalog — implemented (family-level, unverified)
3. Firmware metadata and image identification — implemented (filename, archive entry listing and SHA-256 only)
4. Boot image header and AVB metadata inspection — planned, read-only
5. Magisk documentation/integration workflow — planned
6. Bootloader state guidance — planned
7. External fastboot bridge with explicit confirmation and safeguards — planned
8. Root verification and recovery guidance — planned

## License

MIT. See [LICENSE](LICENSE). Third-party tools and trademarks remain the property of their respective owners.
