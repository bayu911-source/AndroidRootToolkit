# Android Root Toolkit (ART)

A multi-brand Android device information scanner and root-compatibility research assistant, designed to be edited in **AIDE**.

> **Safety scope:** ART is a read-only research assistant. It does not unlock bootloaders, patch images, flash partitions, or grant root. An OEM catalog match, filename, header parse or checksum is not proof that a particular device can be rooted.

## Version 1.8.0

- Language: Java
- UI: Android XML
- IDE targets: AIDE classic Android project and Gradle-based Android IDEs (including compatible CodeAssist versions)
- Build system: Android Gradle Plugin 8.6.1 / Gradle 8.7 / JDK 17
- Android compile SDK: 35
- Package: `com.art.toolkit`
- Minimum Android: 5.0 (API 21)
- Offline OEM catalog: 17 manufacturer families
- Device-specific identity references: 9 selected Google Pixel models (exact codename match only)
- OTA metadata inspection: bounded allowlisted key/value extraction from recognized ZIP metadata entries

## Production APK Signing & Release

The tagged release workflow publishes a production release APK only when all four GitHub Actions repository secrets are configured:

- `ANDROID_KEYSTORE_BASE64`: Base64-encoded Java keystore file.
- `ANDROID_KEYSTORE_PASSWORD`: keystore password.
- `ANDROID_KEY_ALIAS`: signing key alias.
- `ANDROID_KEY_PASSWORD`: signing key password.

Create and retain the signing keystore securely outside the repository. Never commit the keystore, passwords, or signing material to Git. Store the Base64 keystore and passwords in the repository's **Settings → Secrets and variables → Actions**. The workflow decodes the keystore into the runner's temporary directory, builds `assembleRelease`, verifies the APK with `apksigner`, and publishes the APK with a SHA-256 checksum when a `v*` tag is pushed.

**Signing-key continuity:** Keep the same private signing key for future updates. Losing or replacing the key can prevent existing installations from accepting an in-place update. Back up the keystore and recovery information securely. The workflow does not create, upload, or rotate signing keys.

The release workflow is tag-triggered. Do not create a release tag until signing secrets are configured and the build/test pipeline is green.

To generate a signing keystore locally with JDK `keytool`:

```bash
keytool -genkeypair -v \
  -keystore androidroottoolkit-release.jks \
  -alias androidroottoolkit \
  -keyalg RSA -keysize 4096 -validity 10000
```

Convert the keystore to a single-line Base64 value for `ANDROID_KEYSTORE_BASE64`:

```bash
base64 androidroottoolkit-release.jks | tr -d '\\n'
```

Enter the keystore and key passwords into their respective GitHub Actions secrets. Do not put the generated Base64 value or passwords in source files, issues, chat messages, or workflow logs.

## Diagnostic Report Export (v1.6.0)
- Combines the currently displayed device scan, OEM profile, firmware analysis, root/ADB, Magisk/Zygisk and bootloader/Fastboot sections into a plain-text report.
- Saves through Android Storage Access Framework (`ACTION_CREATE_DOCUMENT`) to a user-selected destination; no broad storage permission is requested.
- Shares the report through Android Sharesheet using `ACTION_SEND`.
- Export is read-only and does not include raw firmware contents. Sections that have not been run retain their on-screen guidance text.

## Features

### Bootloader & Fastboot Diagnostics (read-only)
- Reads `ro.boot.flash.locked`, `ro.boot.vbmeta.device_state`, `ro.boot.verifiedbootstate` and `ro.bootloader` when exposed by the build.
- Reports a cautious locked/unlocked assessment only when properties provide recognizable values; conflicting or missing data remains indeterminate.
- Enumerates externally attached USB devices using Android USB Host APIs and lists vendor/product IDs and interface descriptors.
- Flags the common Fastboot USB interface signature (`0xff/0x42/0x03`) as a candidate only; it does not claim the USB interface or send Fastboot commands.
- USB Host is declared optional, so devices without USB Host support can still install and use the app.

**Fastboot limitations:** Properties are vendor-dependent and are not authoritative proof of bootloader state. USB interface matching is heuristic and does not establish a Fastboot session. A phone cannot inspect its own bootloader through its own USB port; this screen is for an Android host device connected to another device in bootloader mode. No unlock, erase, flash or partition operation is implemented.

### Magisk & Zygisk Indicators (read-only)
- Checks whether the known official Magisk package ID `com.topjohnwu.magisk` is visible to PackageManager.
- Checks common Magisk filesystem marker paths, subject to app sandbox visibility.
- Scans the current process mount table for visible Magisk-related mount hints, with bounded line and result counts.
- Reports Zygisk as not directly verifiable from an ordinary app sandbox; does not infer that Zygisk is enabled from unrelated indicators.
- Does not execute `su`, request root access, install modules or change device state.

**Magisk/Zygisk limitations:** Package visibility and SELinux may hide indicators. A missing marker does not prove Magisk is absent, and a visible marker does not prove root access works. The scanner cannot reliably establish whether Zygisk is enabled or active.

### Root Environment & ADB Diagnostics (read-only)
- Checks common system paths for an `su` binary without executing it or requesting superuser access.
- Reads the USB debugging setting through Android settings APIs.
- Reads ADB TCP port, USB configuration, bootloader/vbmeta/verified-boot state and `ro.debuggable` from system properties when exposed.
- Reads the SELinux enforcement flag from `/sys/fs/selinux/enforce` when accessible.
- Reports build type and build tags as contextual indicators only.
- Runs in a background task and does not modify settings, partitions or files.

**Diagnostics limitations:** An absent `su` binary does not prove that root is unavailable; a present binary does not prove that root works. The app deliberately does not execute `su`, because doing so may trigger a superuser authorization prompt. Bootloader properties can be missing, vendor-specific or spoofed. ADB being enabled does not prove a host is connected. SELinux status may be unavailable due to platform restrictions.

## Existing Toolkit Features

### Device Scanner
Reads manufacturer, brand, model, device codename, product, board, hardware, Android version, SDK, security patch, build fingerprint, bootloader string and CPU ABIs.

### Device-Specific Identity Profiles (v1.3.0)
- Adds an exact-codename identity reference database for selected Google Pixel devices: Pixel 6/6 Pro/6a, Pixel 7/7 Pro/7a and Pixel 8/8 Pro/8a.
- Displays the reference model name and chipset family when the scanned manufacturer/brand is Google and the device codename matches exactly.
- Does not fuzzy-match model names or assume that a similar codename is equivalent.
- Records are explicitly labelled `IDENTITY REFERENCE ONLY`. They do not certify root compatibility, bootloader unlockability, firmware region/build, partition layout or a root method.
- Other OEMs and unlisted devices remain unmatched rather than receiving speculative profiles. The database is structured for future evidence-backed additions.

### Multi-Brand OEM Catalog
Recognizes 17 OEM families: Samsung, Xiaomi/Redmi/POCO, Google Pixel, OnePlus, OPPO, realme, vivo, Infinix, TECNO, Motorola, ASUS, Sony, Nothing, Huawei, HONOR, Lenovo and HMD/Nokia. Family recognition is not device-specific root certification.

### Firmware Analyzer (read-only)
- Select a file using Android Storage Access Framework; no broad storage permission is requested.
- Calculate file size and SHA-256 by streaming the selected file.
- Recognize common image filenames: `boot.img`, `init_boot.img`, `vendor_boot.img`, `recovery.img`, `dtbo.img` and `vbmeta.img`.
- For ZIP archives, inspect central-directory entry names and list matching image candidates plus `payload.bin` without decompressing entries.
- A selected ZIP is temporarily copied into the app's private cache for central-directory inspection, then deleted.
- Does not extract archive entries, patch images, write partitions, or flash data.

### OTA Package Metadata Inspector (v1.5.0)
- For ZIP packages, looks for `META-INF/com/android/metadata` (and narrowly recognized alternate metadata paths).
- Reads at most 64 KiB of decompressed metadata and reports only allowlisted fields such as `pre-device`, `post-build`, `post-build-incremental`, `post-sdk-level`, `post-security-patch-level`, `ota-type` and `post-timestamp`.
- Does not extract payloads, install packages, validate signatures or prove that an OTA is intended for this device. Metadata is untrusted package-provided text.

### Firmware-to-Device Compatibility Checker (v1.4.0)
- Compares the running device's Android major version with the OS version encoded in a parsed Android boot image header when both are available.
- Reports a major-version mismatch as a warning signal, not definitive proof that the image is for another device.
- A matching Android major version is reported only as a weak consistency signal; the result remains `DEVICE NOT VERIFIED`.
- ZIP entry names, image filenames, file size and SHA-256 are not treated as device identity metadata.
- If the image does not expose a usable OS version (including vendor boot/vbmeta and ZIP-only scans), the result remains insufficient data.
- The checker does not claim exact model, codename, region, firmware fingerprint, partition layout or bootloader compatibility. It never authorizes or performs flashing.

### Android Boot Image Inspector (read-only)
- Detect Android boot image magic `ANDROID!`.
- Parse legacy boot header versions 0, 1 and 2.
- Parse modern boot header versions 3 and 4.
- Read kernel and ramdisk sizes, legacy page size, second stage, recovery DTBO and DTB sizes.
- For modern boot images, read encoded OS version, encoded security patch, command line and v4 boot signature size.
- Detect vendor boot magic `VNDRBOOT` and parse vendor boot header versions 3 and 4, including vendor ramdisk, DTB, ramdisk table and bootconfig sizes.
- Detect AVB vbmeta magic `AVB0` and the AVB footer marker `AVBf`.
- Parse the fixed 256-byte vbmeta header: required libavb version, authentication/auxiliary block sizes, algorithm ID, rollback index, flags and rollback-index location.
- Report hash/signature sizes, public-key and public-key-metadata sizes, descriptor block size and release string.
- Validate declared block lengths and metadata offset/size ranges against their containing blocks without loading the metadata blocks into memory.
- Parse AVB descriptors for Property, Hashtree, Hash, Kernel Command Line and Chain Partition records; unknown descriptor tags are identified without attempting to interpret their payloads.
- Report descriptor counts and bounded summaries of partition names, hash algorithms, image/tree sizes, command-line flags, chain rollback locations and property key/value previews.
- Validate descriptor header lengths and variable-field bounds before reading descriptor strings; summaries are capped to avoid unbounded memory use.
- Recalculate the vbmeta SHA-256 or SHA-512 digest over the 256-byte header plus auxiliary data block, then compare it with the stored authentication-block digest for supported AVB algorithms.
- Check RSA public-key blob structure and expected modulus size for the selected algorithm; display a SHA-256 fingerprint and a short hexadecimal preview of public-key metadata.
- Verify supported AVB RSA PKCS#1 v1.5 signatures (SHA-256/SHA-512 with 2048/4096/8192-bit RSA) using the public key embedded in vbmeta, after the vbmeta digest matches.
- Copy the selected image to private cache for random-access parsing, then delete the temporary copy.

**Inspector limitations:** This is a read-only inspection tool. It does not decompress ramdisks, fully parse vendor ramdisk table entries, decode OTA payloads, verify partition hash/hashtree payloads, establish trust in an embedded public key, validate chained vbmeta trust, enforce rollback indexes, or establish device/firmware compatibility. An RSA result of `VALID` means only that the signature matches the public key embedded in that vbmeta image; it does not prove that the key is trusted. AVB metadata range checks and header/component-bound checks are not proof of image or device integrity.

## Project layout (AIDE classic Android project)

```
AndroidRootToolkit/
├── AndroidManifest.xml
├── settings.gradle
├── build.gradle
├── gradle.properties
├── .gitignore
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
│   ├── FirmwareAnalyzer.java
│   ├── FirmwareDeviceCompatibilityChecker.java
│   ├── BootImageInfo.java
│   └── BootImageInspector.java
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
6. Tap **SCAN BOOTLOADER & USB FASTBOOT** to inspect boot properties and external USB interface candidates.
7. Tap **SCAN MAGISK INDICATORS** to check visible Magisk markers and mount hints.
8. Tap **RUN READ-ONLY DIAGNOSTICS** to inspect root/ADB indicators, boot state and SELinux without requesting root access.
9. Tap **SELECT FIRMWARE FILE** and choose a raw `.img` file to inspect its boot header, or a ZIP package to list candidate image names. Large files may take time to hash and copy to private cache.

The file picker uses Android's Storage Access Framework. The app reads only the file selected by the user and does not require broad storage access. Temporary analysis copies are stored in app-private cache and deleted after processing.

## Build with a Gradle-based Android IDE or Termux

This repository now includes a root-level Gradle Android application build. The original AIDE-style source layout is preserved: the Gradle configuration points directly to `AndroidManifest.xml`, `src/` and `res/`, so no source-file migration is required.

### Requirements

- JDK 17
- Gradle 8.7 (or a compatible Gradle 8.x installation)
- Android SDK Platform 35 and Android Build Tools 35.x
- Android Gradle Plugin 8.6.1 (resolved automatically by Gradle)

### Build command

From the repository root, after configuring the Android SDK path:

```sh
gradle assembleDebug
```

The debug APK is normally written to `build/outputs/apk/debug/AndroidRootToolkit-debug.apk`.

On Termux, installing Java and Gradle alone is not sufficient: a working Android SDK and compatible build-tools must also be available and executable on the device architecture. Google's standard Linux command-line SDK tools are distributed for x86_64, so native ARM Termux setups may need a separate supported build environment. Do not treat a successful Gradle installation as proof that Android APK compilation is ready.

In CodeAssist, open/import the repository as a Gradle project. Compatibility depends on the CodeAssist release supporting Android Gradle Plugin 8.6.1, Gradle 8.7 and JDK 17. If it reports an unsupported plugin or Gradle version, do not change the application source; use a supported Gradle IDE/build environment instead.

### Automated tests (v1.8.0)

GitHub Actions runs three independent jobs: debug APK build, JVM unit tests, and Android emulator E2E tests. The build job uploads its APK independently, so an emulator or test failure does not block the debug APK artifact. Unit tests cover conservative OEM compatibility classification and synthetic Android boot image v3 headers, including truncated headers, invalid component bounds and unknown magic; emulator tests cover UI smoke flows. Reports are uploaded separately for unit and E2E tests. These checks do not certify behavior on every physical device or validate firmware flashing.

The GitHub Actions workflow runs instrumented UI smoke tests on an Android 10 emulator. The suite checks app launch, device scan and report rendering, the Storage Access Framework firmware and report-save picker launch/cancel paths, report sharing, and read-only root, Magisk and Fastboot diagnostic report rendering. These tests validate emulator UI flows; they do not certify behavior on every physical device or validate firmware flashing.

## Build APK through GitHub Actions

1. Open the repository's **Actions** tab.
2. Select **Android build**.
3. Choose **Run workflow** and confirm the `main` branch.
4. When the run completes successfully, open that run and download the `AndroidRootToolkit-debug-apk` artifact. The artifact is retained for 14 days.

A workflow run must finish successfully before an APK artifact is available. A workflow configuration or commit alone does not mean the APK has been built.

## Compatibility result meanings

- `NOT VERIFIED`: required device identification data is missing.
- `OEM PROFILE NOT FOUND`: manufacturer/brand is not in the offline catalog; this does not mean root is impossible.
- `NEEDS VERIFICATION`: required firmware/device information is incomplete.
- `OEM PROFILE FOUND - DEVICE NOT VERIFIED`: OEM family matched, but model-specific compatibility is not certified.

## Important limitations

The displayed `Build.BOOTLOADER` value is informational and is not a reliable unlocked/locked-state detector. Firmware filename, checksum, boot header and AVB markers do not prove model, region, firmware-build or partition compatibility. A future verified device profile must record exact model code, codename, region/carrier variant, firmware fingerprint, chipset, partition layout, boot image provenance and bootloader policy.

## Safety

- Back up important data before any bootloader or firmware operation.
- Bootloader unlocking commonly wipes user data and may affect warranty or device security.
- Never flash an image unless it is verified for the exact model, codename and firmware build.
- Never use a generic image across different device variants.
- Follow the manufacturer's instructions and applicable local laws.

## Roadmap

- Device-specific identity profile framework — implemented for selected Google Pixel codenames; root/firmware compatibility certification remains unverified.
- Firmware-to-device comparison — implemented as a conservative Android major-version consistency check; exact device compatibility remains unverified. OTA metadata inspection is informational only.

1. Device Scanner — implemented
2. OEM compatibility catalog — implemented (family-level, unverified)
3. Firmware metadata and image identification — implemented (filename, bounded OTA metadata allowlist, archive entry listing and SHA-256)
4. Android boot and vendor boot header inspection — implemented (read-only structural parsing)
5. Gradle build configuration while preserving the AIDE source layout — implemented
6. Bootloader & Fastboot diagnostics — implemented (property hints and external USB interface discovery only; no commands sent)
7. Magisk & Zygisk indicator scan — implemented (heuristic, read-only; Zygisk state not directly verifiable)
8. Root environment & ADB diagnostics — implemented (read-only indicators; no `su` execution)
9. AVB header, descriptor parsing, vbmeta digest comparison and embedded-key RSA signature verification — implemented (supported SHA-256/SHA-512 and RSA sizes); trusted-key pinning, partition hash/hashtree validation and chained vbmeta trust validation — planned
10. Magisk documentation/integration workflow — planned
11. Bootloader state guidance — planned
12. External fastboot bridge with explicit confirmation and safeguards — planned
13. Root verification and recovery guidance — planned

## License

MIT. See [LICENSE](LICENSE). Third-party tools and trademarks remain the property of their respective owners.
