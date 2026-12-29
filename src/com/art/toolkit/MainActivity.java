package com.art.toolkit;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

public class MainActivity extends Activity {

    private TextView outputText;
    private TextView profileText;
    private Button scanButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        outputText = (TextView) findViewById(R.id.outputText);
        profileText = (TextView) findViewById(R.id.profileText);
        scanButton = (Button) findViewById(R.id.scanButton);

        scanButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                runScanner();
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
    }

    private void append(StringBuilder text, String label, String value) {
        text.append(label)
                .append(": ")
                .append(value == null ? "Unknown" : value)
                .append("\n");
    }
}
