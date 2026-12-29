package com.art.toolkit;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

public class MainActivity extends Activity {

    private TextView outputText;
    private Button scanButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        outputText = (TextView) findViewById(R.id.outputText);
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
        text.append("No root, unlock or flashing operation was performed.");

        outputText.setText(text.toString());
    }

    private void append(StringBuilder text, String label, String value) {
        text.append(label)
                .append(": ")
                .append(value == null ? "Unknown" : value)
                .append("\n");
    }
}
