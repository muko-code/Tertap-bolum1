package com.tertap.app.writer;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import com.tertap.app.TertapActivity;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(qualifiers = "tr", sdk = 28)
public class WriterColorsTest {
    @Test public void hexRequiresSixDigits() {
        assertEquals(Integer.valueOf(0xff00abef), WriterColors.parse("#00aBeF"));
        assertEquals(WriterColors.parse("#00abef"), WriterColors.parse("00ABEF"));
        for (String bad : new String[]{"", "#", "12345", "#1234567", "00000g", " 123456", null})
            assertNull(WriterColors.parse(bad));
    }

    @Test public void presetsAndLastValidValueSurviveReload() {
        SharedPreferences prefs = RuntimeEnvironment.getApplication().getSharedPreferences("writer", 0);
        WriterColors colors = new WriterColors(prefs);
        colors.preset(false);
        int[] defaults = new int[6];
        for (int i = 0; i < 6; i++) defaults[i] = colors.value(i);
        colors.preset(true);
        WriterColors loaded = new WriterColors(prefs);
        for (int i = 0; i < 6; i++) {
            assertNotEquals(defaults[i], loaded.value(i));
            assertEquals(colors.value(i), loaded.value(i));
        }
        assertTrue(loaded.update(2, "aAbBcc"));
        assertFalse(loaded.update(2, "#1"));
        assertEquals(0xffaabbcc, new WriterColors(prefs).value(2));
        loaded.preset(false);
        WriterColors reset = new WriterColors(prefs);
        for (int i = 0; i < 6; i++) assertEquals(defaults[i], reset.value(i));
    }

    private View find(View view, String label) {
        if (label == null && view instanceof EditText) return view;
        if (label != null && view instanceof TextView && label.contentEquals(((TextView)view).getText())) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View match = find(group.getChildAt(i), label);
                if (match != null) return match;
            }
        }
        return null;
    }

    @Test public void liveDialogAndEmergencyReset() {
        try (org.robolectric.android.controller.ActivityController<TertapActivity> controller = Robolectric.buildActivity(TertapActivity.class).setup()) {
            WriterActivity a = controller.get();
            assertTrue(a.command("renkler"));
            AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
            View root = dialog.getWindow().getDecorView();
            EditText input = (EditText)find(root, null);
            find(root, "BEYAZ").performClick();
            assertEquals("#FAFAFA", input.getText().toString());
            input.setText("#aabb");
            assertEquals(0xfffafafa, a.colors.value(0));
            input.append("cc");
            assertEquals(0xffaabbcc, a.colors.value(0));
            assertEquals("#aabbcc", input.getText().toString());
            find(root, "VARSAYILAN").performClick();
            assertEquals("#000000", input.getText().toString());
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            for (String command : new String[]{"renkler varsayılan", "renkler varsayilan"}) {
                a.colors.preset(true);
                assertTrue(a.command(command));
                assertEquals(0xff000000, a.colors.value(0));
            }
        }
    }
}
