package com.art.toolkit;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.AsyncTask;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import java.io.OutputStream;

public class MainActivity extends Activity {

    private static final int REQUEST_FIRMWARE = 4102;
    private static final int REQUEST_EXPORT_REPORT = 4103;

    private TextView outputText;
    private TextView profileText;
    private TextView firmwareText;
    private Button scanButton;
    private Button selectFirmwareButton;
    private Button rootDiagnosticsButton;
    private TextView rootDiagnosticsText;
    private Button magiskDiagnosticsButton;
    private TextView magiskDiagnosticsText;
    private Button fastbootDiagnosticsButton;
    private TextView fastbootDiagnosticsText;
    private TextView deviceSpecificProfileText;
    private Button exportReportButton;
    private Button shareReportButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        outputText = (TextView) findViewById(R.id.outputText);
        profileText = (TextView) findViewById(R.id.profileText);
        firmwareText = (TextView) findViewById(R.id.firmwareText);
        scanButton = (Button) findViewById(R.id.scanButton);
        selectFirmwareButton =
                (Button) findViewById(R.id.selectFirmwareButton);
        rootDiagnosticsButton =
                (Button) findViewById(R.id.rootDiagnosticsButton);
        rootDiagnosticsText =
                (TextView) findViewById(R.id.rootDiagnosticsText);
        magiskDiagnosticsButton =
                (Button) findViewById(R.id.magiskDiagnosticsButton);
        magiskDiagnosticsText =
                (TextView) findViewById(R.id.magiskDiagnosticsText);
        fastbootDiagnosticsButton =
                (Button) findViewById(R.id.fastbootDiagnosticsButton);
        fastbootDiagnosticsText =
                (TextView) findViewById(R.id.fastbootDiagnosticsText);
        deviceSpecificProfileText =
                (TextView) findViewById(R.id.deviceSpecificProfileText);
        exportReportButton = (Button) findViewById(R.id.exportReportButton);
        shareReportButton = (Button) findViewById(R.id.shareReportButton);

        scanButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                runScanner();
            }
        });

        fastbootDiagnosticsButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                runFastbootDiagnostics();
            }
        });

        magiskDiagnosticsButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                runMagiskDiagnostics();
            }
        });

        rootDiagnosticsButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                runRootDiagnostics();
            }
        });

        exportReportButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                exportReport();
            }
        });

        shareReportButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                shareReport();
            }
        });

        selectFirmwareButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                openFirmwarePicker();
            }
        });
    }

    private void runScanner() {
        DeviceInfo device = DeviceScanner.scan();
        CompatibilityEngine.Result result =
                CompatibilityEngine.analyze(device);

        StringBuilder text = new StringBuilder();

        text.append("DEVICE INFORMATION\n\n");
        append(text, "Manufacturer", device.manufacturer);
        append(text, "Brand", device.brand);
        append(text, "Model", device.model);
        append(text, "Codename", device.device);
        append(text, "Product", device.product);
        append(text, "Hardware", device.hardware);
        append(text, "Board", device.board);
        append(text, "Android", device.androidVersion);
        append(text, "SDK", String.valueOf(device.sdk));
        append(text, "Security patch", device.securityPatch);
        append(text, "Bootloader property", device.bootloader);
        append(text, "Build fingerprint", device.fingerprint);

        text.append("CPU ABI: ");
        if (device.cpuAbis != null) {
            for (int i = 0; i < device.cpuAbis.length; i++) {
                if (i > 0) {
                    text.append(", ");
                }
                text.append(device.cpuAbis[i]);
            }
        }
        text.append("\n\n");

        text.append("ROOT COMPATIBILITY\n\n");
        append(text, "Status", result.status);
        append(text, "Assessment", result.message);
        append(text, "Next step", result.nextStep);

        text.append("\nSAFETY NOTICE\n");
        text.append("This scan is informational only. ");
        text.append("The bootloader property does not prove unlock state. ");
        text.append("No root, unlock, patch or flashing operation was performed.");

        outputText.setText(text.toString());

        StringBuilder profile = new StringBuilder();
        profile.append("OFFLINE OEM CATALOG\n\n");
        append(profile, "Database version", DeviceProfileDatabase.DATABASE_VERSION);
        append(profile, "OEM profiles", String.valueOf(result.catalogVersion));
        append(profile, "Matched profile", result.profileName);
        append(profile, "Profile ID", result.profileId == null ? "None" : result.profileId);
        append(profile, "Verification note", result.profileNote);
        profile.append("\nCatalog matches identify OEM families only. ");
        profile.append("They are not proof that a particular model or firmware can be rooted.");

        profileText.setText(profile.toString());

        DeviceSpecificProfile specific =
                DeviceSpecificProfileDatabase.find(device);
        StringBuilder specificReport = new StringBuilder();
        specificReport.append("DEVICE-SPECIFIC IDENTITY PROFILE\n\n");
        append(specificReport, "Database version",
                DeviceSpecificProfileDatabase.DATABASE_VERSION);
        append(specificReport, "Reference records",
                String.valueOf(DeviceSpecificProfileDatabase.size()));
        if (specific == null) {
            specificReport.append("No exact device profile matched.\n");
            specificReport.append("This does not mean the device is unsupported. ");
            specificReport.append("The current v1.3.0 identity catalog contains selected Google Pixel records only.\n");
        } else {
            append(specificReport, "Profile ID", specific.id);
            append(specificReport, "Manufacturer", specific.manufacturer);
            append(specificReport, "Model reference", specific.modelName);
            append(specificReport, "Codename", specific.codename);
            append(specificReport, "Chipset reference", specific.chipset);
            append(specificReport, "Evidence level", specific.evidenceLevel);
            append(specificReport, "Note", specific.note);
        }
        specificReport.append("\nThis is an identity reference, not root compatibility certification. ");
        specificReport.append("It does not validate region, carrier, firmware fingerprint, partition layout or unlock policy.");
        deviceSpecificProfileText.setText(specificReport.toString());
    }




    private void runFastbootDiagnostics() {
        fastbootDiagnosticsText.setText(
                "Checking boot state and connected USB devices...");
        fastbootDiagnosticsButton.setEnabled(false);

        new AsyncTask<Void, Void, FastbootDiagnosticsInfo>() {
            @Override
            protected FastbootDiagnosticsInfo doInBackground(Void... unused) {
                return FastbootDiagnosticsScanner.scan(MainActivity.this);
            }

            @Override
            protected void onPostExecute(FastbootDiagnosticsInfo info) {
                StringBuilder report = new StringBuilder();
                report.append("BOOTLOADER & FASTBOOT DIAGNOSTICS\n\n");
                append(report, "Bootloader assessment", info.bootloaderAssessment);
                append(report, "ro.boot.flash.locked", info.flashLocked);
                append(report, "vbmeta device state", info.vbmetaState);
                append(report, "Verified boot state", info.verifiedBootState);
                append(report, "Bootloader version", info.bootloaderVersion);
                append(report, "Fastboot USB detection", info.fastbootUsbStatus);
                report.append("\nUSB DEVICE DETAILS\n");
                report.append(info.usbDevices);
                report.append("\nLIMITATIONS\n");
                report.append(info.limitation);
                fastbootDiagnosticsText.setText(report.toString());
                fastbootDiagnosticsButton.setEnabled(true);
            }
        }.execute();
    }

    private void runMagiskDiagnostics() {
        magiskDiagnosticsText.setText(
                "Checking visible Magisk indicators...");
        magiskDiagnosticsButton.setEnabled(false);

        new AsyncTask<Void, Void, MagiskEnvironmentInfo>() {
            @Override
            protected MagiskEnvironmentInfo doInBackground(Void... unused) {
                return MagiskEnvironmentScanner.scan(MainActivity.this);
            }

            @Override
            protected void onPostExecute(MagiskEnvironmentInfo info) {
                StringBuilder report = new StringBuilder();
                report.append("MAGISK & ZYGISK INDICATORS\n\n");
                append(report, "Magisk app", info.magiskAppStatus);
                append(report, "Filesystem markers", info.filesystemMarkers);
                append(report, "Mount hints", info.mountHints);
                append(report, "Zygisk assessment", info.zygiskStatus);
                report.append("\nLIMITATIONS\n");
                report.append(info.limitations);
                magiskDiagnosticsText.setText(report.toString());
                magiskDiagnosticsButton.setEnabled(true);
            }
        }.execute();
    }

    private void runRootDiagnostics() {
        rootDiagnosticsText.setText(
                "Running read-only environment checks...");
        rootDiagnosticsButton.setEnabled(false);

        new AsyncTask<Void, Void, RootEnvironmentInfo>() {
            @Override
            protected RootEnvironmentInfo doInBackground(Void... unused) {
                return RootEnvironmentScanner.scan(MainActivity.this);
            }

            @Override
            protected void onPostExecute(RootEnvironmentInfo info) {
                StringBuilder report = new StringBuilder();
                report.append("ROOT ENVIRONMENT & ADB DIAGNOSTICS\n\n");
                append(report, "su binary indicator", info.suBinaryStatus);
                append(report, "Detected paths", info.suBinaryLocations);
                append(report, "Build type", info.buildType);
                append(report, "Build tags", info.buildTags);
                append(report, "USB debugging", info.adbStatus);
                append(report, "ADB TCP port", info.adbTcpPort);
                append(report, "USB configuration", info.usbConfig);
                append(report, "Bootloader locked property", info.bootloaderLock);
                append(report, "vbmeta device state", info.vbmetaDeviceState);
                append(report, "Verified boot state", info.verifiedBootState);
                append(report, "ro.debuggable", info.debuggable);
                append(report, "SELinux", info.selinuxStatus);
                report.append("\nLIMITATIONS\n");
                report.append(info.warning);
                report.append("\n\nNo root command was executed. No setting or partition was changed.");
                rootDiagnosticsText.setText(report.toString());
                rootDiagnosticsButton.setEnabled(true);
            }
        }.execute();
    }

    private void openFirmwarePicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, REQUEST_FIRMWARE);
    }

    @Override
    protected void onActivityResult(
            int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == REQUEST_EXPORT_REPORT
                && resultCode == RESULT_OK
                && data != null
                && data.getData() != null) {
            OutputStream output = null;
            try {
                output = getContentResolver().openOutputStream(data.getData());
                if (output == null) {
                    throw new java.io.IOException("Unable to open destination");
                }
                output.write(composeReport().getBytes("UTF-8"));
                output.flush();
                Toast.makeText(this, "Diagnostic report saved", Toast.LENGTH_LONG).show();
            } catch (Exception error) {
                Toast.makeText(this, "Report export failed: "
                        + error.getMessage(), Toast.LENGTH_LONG).show();
            } finally {
                if (output != null) {
                    try { output.close(); } catch (Exception ignored) { }
                }
            }
            return;
        }

        if (requestCode == REQUEST_FIRMWARE
                && resultCode == RESULT_OK
                && data != null
                && data.getData() != null) {

            final Uri selectedUri = data.getData();
            firmwareText.setText(
                    "Analyzing selected file...\nPlease keep the app open.");

            new AsyncTask<Uri, Void, String>() {

                @Override
                protected String doInBackground(Uri... uris) {
                    try {
                        FirmwareInfo info = FirmwareAnalyzer.analyze(
                                MainActivity.this, uris[0]);

                        BootImageInfo bootInfo = null;
                        String lowerName = info.fileName == null
                                ? "" : info.fileName.toLowerCase(java.util.Locale.US);

                        if (!"ZIP archive".equals(info.containerType)
                                && lowerName.endsWith(".img")) {
                            bootInfo = BootImageInspector.inspect(
                                    MainActivity.this, uris[0]);
                        }

                        return formatFirmwareReport(info, bootInfo);
                    } catch (Exception error) {
                        return "FIRMWARE ANALYSIS ERROR\n\n"
                                + error.getClass().getSimpleName()
                                + ": "
                                + String.valueOf(error.getMessage());
                    }
                }

                @Override
                protected void onPostExecute(String report) {
                    firmwareText.setText(report);
                }
            }.execute(selectedUri);
        }
    }

    private String formatFirmwareReport(
            FirmwareInfo info, BootImageInfo bootInfo) {
        StringBuilder report = new StringBuilder();

        report.append("FIRMWARE ANALYSIS\n\n");
        append(report, "File", info.fileName);
        append(report, "Container", info.containerType);
        append(report, "Image type", info.imageType);
        append(report, "Size", formatBytes(info.sizeBytes));
        append(report, "SHA-256", info.sha256);

        report.append("\nOTA PACKAGE METADATA\n");
        append(report, "Metadata status", info.otaMetadataStatus == null ? "Not applicable (not a ZIP or no metadata entry)" : info.otaMetadataStatus);
        append(report, "Recognized fields", info.otaMetadataSummary == null ? "Unavailable" : info.otaMetadataSummary);

        report.append("\nIMAGE CANDIDATES\n");
        if (info.imageCandidates == null
                || info.imageCandidates.size() == 0) {
            report.append("No known boot-related image names found.\n");
        } else {
            for (int i = 0; i < info.imageCandidates.size(); i++) {
                report.append("- ")
                        .append(info.imageCandidates.get(i))
                        .append("\n");
            }
        }

        report.append("\nASSESSMENT\n");
        report.append(info.assessment);
        report.append("\n\nFIRMWARE-TO-DEVICE COMPARISON\n");
        FirmwareDeviceCompatibilityChecker.Result compatibility =
                FirmwareDeviceCompatibilityChecker.evaluate(
                        DeviceScanner.scan(), info, bootInfo);
        append(report, "Status", compatibility.status);
        append(report, "Current device", compatibility.deviceIdentity);
        append(report, "Selected firmware", compatibility.firmwareIdentity);
        append(report, "Assessment", compatibility.assessment);
        append(report, "Next step", compatibility.nextStep);
        report.append("Important: this comparison cannot certify target model, codename, region, build fingerprint or partition compatibility.\n");

        report.append("\n\nSAFETY WARNING\n");
        report.append(info.warning);
        if (bootInfo != null) {
            report.append("\n\nANDROID BOOT IMAGE INSPECTION\n\n");
            append(report, "Recognized", String.valueOf(bootInfo.recognized));
            append(report, "Format", bootInfo.format);
            append(report, "Magic", bootInfo.magic);
            append(report, "Header version",
                    bootInfo.headerVersion < 0
                            ? "Not available"
                            : String.valueOf(bootInfo.headerVersion));
            append(report, "Image size", formatBytes(bootInfo.fileSize));

            if (bootInfo.vendorBootImage) {
                append(report, "Vendor ramdisk size",
                        formatBytes(bootInfo.vendorRamdiskSize));
                append(report, "Page size", String.valueOf(bootInfo.pageSize));
                append(report, "DTB size", formatBytes(bootInfo.dtbSize));
                append(report, "DTB address",
                        String.format(java.util.Locale.US, "0x%016x", bootInfo.dtbAddress));
                if (bootInfo.headerVersion >= 4) {
                    append(report, "Vendor ramdisk table size",
                            formatBytes(bootInfo.vendorRamdiskTableSize));
                    append(report, "Vendor ramdisk table entries",
                            String.valueOf(bootInfo.vendorRamdiskTableEntryCount));
                    append(report, "Bootconfig size",
                            formatBytes(bootInfo.bootconfigSize));
                }
                append(report, "Kernel command line", bootInfo.cmdline);
            } else {
                append(report, "Kernel size", formatBytes(bootInfo.kernelSize));
                append(report, "Ramdisk size", formatBytes(bootInfo.ramdiskSize));
            }

            if (!bootInfo.vendorBootImage
                    && bootInfo.headerVersion >= 0
                    && bootInfo.headerVersion <= 2) {
                append(report, "Second stage size",
                        formatBytes(bootInfo.secondSize));
                append(report, "Page size", String.valueOf(bootInfo.pageSize));
                if (bootInfo.headerVersion >= 1) {
                    append(report, "Recovery DTBO size",
                            formatBytes(bootInfo.recoveryDtboSize));
                }
                if (bootInfo.headerVersion >= 2) {
                    append(report, "DTB size", formatBytes(bootInfo.dtbSize));
                }
            } else if (!bootInfo.vendorBootImage
                    && bootInfo.headerVersion >= 3) {
                append(report, "Page size", String.valueOf(bootInfo.pageSize));
                if (bootInfo.headerVersion >= 4) {
                    append(report, "Boot signature size",
                            formatBytes(bootInfo.signatureSize));
                }
                append(report, "OS version", bootInfo.osVersion);
                append(report, "Security patch encoded", bootInfo.securityPatch);
                append(report, "Kernel command line", bootInfo.cmdline);
            }

            if (bootInfo.vbmetaHeaderParsed) {
                report.append("\nAVB VBMETA METADATA\n");
                append(report, "Required libavb version", bootInfo.avbRequiredVersion);
                append(report, "Algorithm", bootInfo.avbAlgorithm);
                append(report, "Authentication block", formatBytes(bootInfo.avbAuthBlockSize));
                append(report, "Auxiliary block", formatBytes(bootInfo.avbAuxBlockSize));
                append(report, "Rollback index", String.valueOf(bootInfo.avbRollbackIndex));
                append(report, "Rollback index location", String.valueOf(bootInfo.avbRollbackIndexLocation));
                append(report, "Flags", String.format(java.util.Locale.US, "0x%08x", bootInfo.avbFlags));
                append(report, "Hashtree disabled", String.valueOf((bootInfo.avbFlags & 1L) != 0));
                append(report, "Verification disabled", String.valueOf((bootInfo.avbFlags & 2L) != 0));
                append(report, "Hash size", formatBytes(bootInfo.avbHashSize));
                append(report, "Signature size", formatBytes(bootInfo.avbSignatureSize));
                append(report, "Public key size", formatBytes(bootInfo.avbPublicKeySize));
                append(report, "Public key metadata size", formatBytes(bootInfo.avbPublicKeyMetadataSize));
                append(report, "Descriptors size", formatBytes(bootInfo.avbDescriptorsSize));
                append(report, "Release string", bootInfo.avbReleaseString);
                report.append("\nAVB DESCRIPTORS\n");
                append(report, "Descriptor count", String.valueOf(bootInfo.avbDescriptorCount));
                append(report, "Descriptor summary", bootInfo.avbDescriptorSummary);
                append(report, "Digest verification", bootInfo.avbDigestVerification);
                append(report, "RSA signature verification", bootInfo.avbSignatureAssessment);
                append(report, "Public key assessment", bootInfo.avbPublicKeyAssessment);
                append(report, "Public key SHA-256 fingerprint", bootInfo.avbPublicKeyFingerprint);
                append(report, "Public key metadata preview (hex)", bootInfo.avbPublicKeyMetadataPreview);
                report.append("RSA verification uses the public key embedded in vbmeta. VALID means the signature matches that embedded key only; key trust, chained vbmeta trust and partition contents are not verified.\n");
                report.append("Note: metadata ranges are checked structurally only; signature authenticity and descriptor semantics are not verified.\n");
            }

            append(report, "Header validation", bootInfo.validation);
            append(report, "AVB marker", bootInfo.avbStatus);
            append(report, "Inspector warning", bootInfo.warning);
        } else if ("ZIP archive".equals(info.containerType)) {
            report.append("\n\nANDROID BOOT IMAGE INSPECTION\n");
            report.append("Skipped: select an extracted .img file to inspect its boot header.\n");
        }

        report.append("\nNo partition was modified.");

        return report.toString();
    }

    private void exportReport() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TITLE, "AndroidRootToolkit-report.txt");
        startActivityForResult(intent, REQUEST_EXPORT_REPORT);
    }

    private void shareReport() {
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_SUBJECT, "Android Root Toolkit diagnostic report");
        intent.putExtra(Intent.EXTRA_TEXT, composeReport());
        startActivity(Intent.createChooser(intent, "Share diagnostic report"));
    }

    private String composeReport() {
        StringBuilder report = new StringBuilder();
        report.append("ANDROID ROOT TOOLKIT - DIAGNOSTIC REPORT\\n");
        report.append("Generated: ").append(new java.util.Date().toString()).append("\\n");
        report.append("Version: 1.6.0\\n");
        report.append("\\n=== DEVICE & COMPATIBILITY ===\\n");
        report.append(outputText.getText()).append("\\n");
        report.append("\\n=== OEM CATALOG ===\\n");
        report.append(profileText.getText()).append("\\n");
        report.append("\\n=== DEVICE IDENTITY PROFILE ===\\n");
        report.append(deviceSpecificProfileText.getText()).append("\\n");
        report.append("\\n=== FIRMWARE ANALYSIS ===\\n");
        report.append(firmwareText.getText()).append("\\n");
        report.append("\\n=== ROOT & ADB DIAGNOSTICS ===\\n");
        report.append(rootDiagnosticsText.getText()).append("\\n");
        report.append("\\n=== MAGISK & ZYGISK INDICATORS ===\\n");
        report.append(magiskDiagnosticsText.getText()).append("\\n");
        report.append("\\n=== BOOTLOADER & FASTBOOT DIAGNOSTICS ===\\n");
        report.append(fastbootDiagnosticsText.getText()).append("\\n");
        report.append("\\nSAFETY: This report is informational. No root command, unlock, flash or partition write was performed by report export.\\n");
        return report.toString();
    }

    private String formatBytes(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        if (bytes < 1024L * 1024L) {
            return String.format(java.util.Locale.US, "%.2f KB",
                    bytes / 1024.0);
        }
        if (bytes < 1024L * 1024L * 1024L) {
            return String.format(java.util.Locale.US, "%.2f MB",
                    bytes / (1024.0 * 1024.0));
        }
        return String.format(java.util.Locale.US, "%.2f GB",
                bytes / (1024.0 * 1024.0 * 1024.0));
    }

    private void append(StringBuilder text, String label, String value) {
        text.append(label)
                .append(": ")
                .append(value == null ? "Unknown" : value)
                .append("\n");
    }
}
