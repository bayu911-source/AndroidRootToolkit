# Android Root Toolkit (ART)

A multi-brand Android device information scanner and root-compatibility research assistant, designed to be edited in **AIDE**.

> **Safety scope:** ART is a read-only research assistant. It does not unlock bootloaders, patch images, flash partitions, or grant root. An OEM catalog match is not a certification that a particular device can be rooted.

## Version 0.2.0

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
The offline database currently recognizes these manufacturer families:

- Samsung
- Xiaomi / Redmi / POCO
- Google Pixel
- OnePlus
- OPPO
- realme
- vivo
- Infinix
- TECNO
- Motorola
- ASUS
- Sony
- Nothing
- Huawei
- HONOR
- Lenovo
- HMD / Nokia

The catalog stores OEM aliases and a research note for each family. It intentionally does not contain blanket claims such as "root supported". Exact model, region, chipset, firmware build, partition layout and bootloader policy must be verified separately.

### Compatibility Engine
- Matches manufacturer and brand values against the offline catalog.
- Reports missing or unrecognized OEM profiles.
- Returns conservative status labels.
- Does not infer bootloader unlock state from `Build.BOOTLOADER`.
- Never initiates a root, unlock, patch or flashing operation.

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
│   └── CompatibilityEngine.java
└── res/
    ├── layout/activity_main.xml
    └── values/strings.xml
```

## Build with AIDE

1. Download the repository ZIP or clone it to your Android device.
2. Extract it and open the folder containing `AndroidManifest.xml` and `project.properties` in AIDE.
3. Ensure the Android API 28 platform is available in AIDE. If not, change `target=android-28` in `project.properties` to an installed platform target.
4. Press **Run**.
5. Tap **SCAN DEVICE**. The screen shows device information, compatibility assessment and OEM catalog match.

If your AIDE version creates a different project structure, create a classic Java Android project and copy the files into the corresponding `src`, `res` and manifest locations.

## Understanding the result

- `NOT VERIFIED`: required device identification data is missing.
- `OEM PROFILE NOT FOUND`: the manufacturer/brand is not in the offline catalog. This does not mean root is impossible.
- `NEEDS VERIFICATION`: an OEM family may match, but required firmware data is unavailable.
- `OEM PROFILE FOUND - DEVICE NOT VERIFIED`: the OEM family matched. This is not model-specific compatibility approval.

## Important limitations

The OEM catalog is a family-level index, not a verified device database. The displayed `Build.BOOTLOADER` value is informational and is not a reliable unlocked/locked-state detector. A future device-specific profile must cite or record exact model code, codename, region/carrier variant, firmware fingerprint, chipset, partition layout, boot image provenance and official bootloader policy.

## Safety

- Back up important data before any bootloader or firmware operation.
- Bootloader unlocking commonly wipes user data and may affect warranty or device security.
- Never flash an image unless it is verified for the exact model, codename and firmware build.
- Never use a generic image across different device variants.
- Follow the manufacturer's instructions and applicable local laws.

## Roadmap

1. Device Scanner — implemented
2. OEM compatibility catalog — implemented (family-level, unverified)
3. Firmware metadata and image identification — planned, read-only
4. Magisk documentation/integration workflow — planned
5. Bootloader state guidance — planned
6. External fastboot bridge with explicit confirmation and safeguards — planned
7. Root verification — planned
8. Recovery and backup guidance — planned

## License

MIT. See [LICENSE](LICENSE). Third-party tools and trademarks remain the property of their respective owners.
