package com.art.toolkit;

import android.app.Activity;
import android.content.Intent;
import android.app.Instrumentation;
import android.widget.TextView;

import androidx.test.espresso.intent.Intents;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import androidx.test.rule.ActivityTestRule;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.intent.Intents.intended;
import static androidx.test.espresso.intent.matcher.IntentMatchers.hasAction;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.containsString;

@RunWith(AndroidJUnit4.class)
public class MainActivityE2ETest {

    @Rule
    public ActivityTestRule<MainActivity> activityRule =
            new ActivityTestRule<MainActivity>(MainActivity.class);

    @Test
    public void launchAndScanDeviceShowsCoreSections() {
        onView(withId(R.id.scanButton)).perform(click());
        onView(withId(R.id.outputText))
                .check(matches(withText(containsString("DEVICE INFORMATION"))));
        onView(withId(R.id.outputText))
                .check(matches(withText(containsString("ROOT COMPATIBILITY"))));
        onView(withId(R.id.profileText))
                .check(matches(withText(containsString("OFFLINE OEM CATALOG"))));
        onView(withId(R.id.deviceSpecificProfileText))
                .check(matches(withText(containsString("DEVICE-SPECIFIC IDENTITY PROFILE"))));
    }

    @Test
    public void firmwareButtonLaunchesSystemDocumentPicker() {
        Intents.init();
        try {
            Intents.intending(hasAction(Intent.ACTION_OPEN_DOCUMENT))
                    .respondWith(new Instrumentation.ActivityResult(
                            Activity.RESULT_CANCELED, null));
            onView(withId(R.id.selectFirmwareButton)).perform(click());
            intended(hasAction(Intent.ACTION_OPEN_DOCUMENT));
        } finally {
            Intents.release();
        }
    }

    @Test
    public void diagnosticActionsRunAndRenderReports() throws Exception {
        onView(withId(R.id.rootDiagnosticsButton)).perform(click());
        waitForText(R.id.rootDiagnosticsText, "ROOT ENVIRONMENT & ADB DIAGNOSTICS");

        onView(withId(R.id.magiskDiagnosticsButton)).perform(click());
        waitForText(R.id.magiskDiagnosticsText, "MAGISK & ZYGISK INDICATORS");

        onView(withId(R.id.fastbootDiagnosticsButton)).perform(click());
        waitForText(R.id.fastbootDiagnosticsText, "BOOTLOADER & FASTBOOT DIAGNOSTICS");
    }


    @Test
    public void exportButtonLaunchesCreateDocumentPicker() {
        Intents.init();
        try {
            Intents.intending(hasAction(Intent.ACTION_CREATE_DOCUMENT))
                    .respondWith(new Instrumentation.ActivityResult(
                            Activity.RESULT_CANCELED, null));
            onView(withId(R.id.exportReportButton)).perform(click());
            intended(hasAction(Intent.ACTION_CREATE_DOCUMENT));
        } finally {
            Intents.release();
        }
    }

    @Test
    public void shareButtonLaunchesAndroidSharesheet() {
        Intents.init();
        try {
            onView(withId(R.id.shareReportButton)).perform(click());
            intended(hasAction(Intent.ACTION_CHOOSER));
        } finally {
            Intents.release();
        }
    }

    private void waitForText(final int viewId, String expected) throws Exception {
        long deadline = System.currentTimeMillis() + 10000L;
        while (System.currentTimeMillis() < deadline) {
            final String[] current = new String[1];
            activityRule.getActivity().runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    TextView view = (TextView) activityRule.getActivity()
                            .findViewById(viewId);
                    current[0] = view.getText().toString();
                }
            });
            if (current[0] != null && current[0].contains(expected)) {
                return;
            }
            Thread.sleep(100L);
        }
        throw new AssertionError("Timed out waiting for UI text: " + expected);
    }
}
