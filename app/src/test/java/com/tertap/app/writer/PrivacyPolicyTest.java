package com.tertap.app.writer;

import android.app.AlertDialog;
import android.content.Intent;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.tertap.app.R;
import com.tertap.app.TertapActivity;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(qualifiers = "tr", sdk = 28)
public class PrivacyPolicyTest {
    private LinearLayout content(AlertDialog dialog) {
        ScrollView scroll = (ScrollView) shadowOf(dialog).getView();
        return (LinearLayout) scroll.getChildAt(0);
    }

    @Test public void policyIsOfflineUntilExternalLinkIsTapped() throws Exception {
        org.robolectric.android.controller.ActivityController<TertapActivity> controller =
            Robolectric.buildActivity(TertapActivity.class).setup();
        try {
            TertapActivity activity = controller.get();
            activity.findViewById(R.id.settings_button).performClick();
            LinearLayout settings = content(ShadowAlertDialog.getLatestAlertDialog());
            int last = settings.getChildCount() - 1;
            assertEquals("Lisanslar ve kaynak kodu", ((TextView) settings.getChildAt(last - 1)).getText());
            TextView button = (TextView) settings.getChildAt(last);
            assertEquals("Gizlilik politikası", button.getText());
            button.performClick();
            AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
            LinearLayout policy = content(dialog);
            TextView body = (TextView) policy.getChildAt(0);
            assertTrue(body.isTextSelectable());
            try (java.util.Scanner scanner = new java.util.Scanner(
                    activity.getAssets().open("gizlilik_politikasi.txt"), "UTF-8")) {
                assertEquals(scanner.useDelimiter("\\A").next(), body.getText().toString());
            }
            assertNull(shadowOf(activity).getNextStartedActivity());
            TextView link = (TextView) policy.getChildAt(policy.getChildCount() - 1);
            String url = "https://muko-code.github.io/Tertap-bolum1/";
            assertEquals("Web'de aç: " + url, link.getText().toString());
            link.performClick();
            Intent intent = shadowOf(activity).getNextStartedActivity();
            assertEquals(Intent.ACTION_VIEW, intent.getAction());
            assertEquals(url, intent.getDataString());
            assertTrue(intent.hasCategory(Intent.CATEGORY_BROWSABLE));
        } finally {
            controller.pause().stop().destroy();
        }
    }
}
