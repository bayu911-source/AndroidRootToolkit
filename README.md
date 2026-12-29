# Android Root Toolkit (ART)

A multi-brand Android device information scanner and root-compatibility research assistant, designed to be edited in **AIDE**.

> **Safety scope:** The initial release is read-only. It does not unlock bootloaders, patch images, flash partitions, or grant root. Compatibility results are deliberately conservative and must not be interpreted as proof that a device can be rooted.

## Version

- Version: 0.1.0
- Language: Java
- UI: Android XML
- IDE target: AIDE
- Package: `com.art.toolkit`
- Minimum Android: 5.0 (API 21)

## Features in 0.1.0

- Read manufacturer, brand, model, device codename, product, board, hardware, Android version, SDK, security patch, build fingerprint, bootloader string and CPU ABIs.
- Run a conservative compatibility pre-check.
- Display why a device still needs firmware and bootloader verification.
- No special permissions and no network access required.

## Project layout (AIDE classic Android project)

```
AndroidRootToolkit/
├── AndroidManifest.xml
├── project.properties
├── README.md
├── src/com/art/toolkit/
│   ├── MainActivity.java
│   ├── DeviceInfo.java
│   ├── DeviceScanner.java
│   └── CompatibilityEngine.java
└── res/
    ├── layout/activity_main.xml
    └── values/strings.xml
```

## Open and build with AIDE

1. Download or clone this repository to your Android device.
2. In AIDE, open the project folder containing `AndroidManifest.xml` and `project.properties`.
3. Allow AIDE to resolve the Android SDK/build target. The project uses Android API 28 as its compile target; install that platform in AIDE if it is offered, or adjust `project.properties` to an installed target.
4. Press **Run** to compile, install and launch the app.
5. Tap **SCAN DEVICE** and review the output.

If your AIDE version creates a project with a different folder layout, create a Java Android project in AIDE and copy the files into its matching `src`, `res`, and manifest locations.

## Compatibility engine limitations

The engine currently returns `NEEDS VERIFICATION` for a readable device. A manufacturer/model match alone is not sufficient. Before any future installation workflow, a device profile must be tied to the exact device codename, region/carrier variant, firmware build, partition layout, boot image source and bootloader policy.

The displayed `Build.BOOTLOADER` value is an informational build property; it is **not** a reliable unlocked/locked-state detector.

## Planned roadmap

1. Device Scanner (implemented)
2. Root Compatibility Engine (conservative baseline implemented)
3. Firmware metadata and image identification (read-only)
4. Magisk documentation/integration workflow
5. Bootloader state guidance and device-specific checks
6. External fastboot bridge with explicit confirmation and safeguards
7. Root verification
8. Recovery and backup guidance

## Safety

- Back up important data before any bootloader or firmware operation.
- Unlocking a bootloader commonly wipes user data and may affect warranty or device security.
- Never flash an image unless it is verified for the exact model, codename and firmware build.
- Do not use a generic image across different device variants.
- Follow the device manufacturer's instructions and applicable local laws.

## License

MIT. See [LICENSE](LICENSE). Third-party tools and trademarks remain the property of their respective owners.
