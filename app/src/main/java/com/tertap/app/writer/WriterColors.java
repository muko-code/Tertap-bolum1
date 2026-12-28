package com.tertap.app.writer;

import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.widget.*;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.WindowCompat;
import com.tertap.app.R;

final class WriterColors {
    private static final String[] KEYS = {"page", "ink", "menu", "bar", "labels", "accent"};
    private static final int[] DARK = {0xff000000, 0xffe8e8e8, 0xff000000, 0xff000000, 0xffffffff, 0xff262626};
    private static final int[] LIGHT = {0xfffafafa, 0xff222222, 0xfff0f1f2, 0xffe7e9eb, 0xff242628, 0xffcbd0d5};
    private final SharedPreferences prefs;
    // Missing overrides preserve the original variations (headings, command hints, status strip).
    private final Integer[] overrides = new Integer[KEYS.length];

    WriterColors(SharedPreferences prefs) {
        this.prefs = prefs;
        for (int i = 0; i < KEYS.length; i++) {
            String key = "colors." + KEYS[i];
            if (prefs.contains(key)) overrides[i] = prefs.getInt(key, DARK[i]);
        }
    }

    static Integer parse(String hex) {
        if (hex == null || !hex.matches("#?[0-9a-fA-F]{6}")) return null;
        return 0xff000000 | Integer.parseInt(hex.substring(hex.length() - 6), 16);
    }

    int value(int index) { return originalOr(index, DARK[index]); }
    private int originalOr(int i, int original) { return overrides[i] == null ? original : overrides[i]; }
    int bar(int original) { return originalOr(3, original); }
    int label(int original) { return originalOr(4, original); }
    int accent(int original) { return originalOr(5, original); }

    boolean update(int index, String hex) {
        Integer color = parse(hex);
        if (color == null) return false;
        overrides[index] = color;
        prefs.edit().putInt("colors." + KEYS[index], color).apply();
        return true;
    }

    void preset(boolean white) {
        SharedPreferences.Editor edit = prefs.edit();
        for (int i = 0; i < KEYS.length; i++) {
            String key = "colors." + KEYS[i];
            overrides[i] = white ? LIGHT[i] : null;
            if (white) edit.putInt(key, LIGHT[i]);
            else edit.remove(key);
        }
        edit.apply();
    }

    void apply(WriterActivity a) {
        View root = a.findViewById(R.id.activity_tertap_root_view);
        int page = value(0), bar = value(3);
        // The navigation inset is outside the toolbar, including on Android 15+.
        root.setBackground(new ColorDrawable(page) {
            private final Paint paint = new Paint();
            @Override public void draw(Canvas canvas) {
                super.draw(canvas);
                paint.setColor(bar);
                canvas.drawRect(0, root.getHeight() - root.getPaddingBottom(),
                    root.getWidth(), root.getHeight(), paint);
            }
        });
        a.editorView.setBackgroundColor(page);
        a.editorView.setScreenInk(overrides[1]);
        a.findViewById(R.id.terminal_view).setBackgroundColor(page);
        for (int i = 0; i < a.library.desk.getChildCount(); i++) {
            View child = a.library.desk.getChildAt(i);
            if (child instanceof TextView)
                ((TextView) child).setTextColor(originalOr(1, i == 2 ? 0xffcccccc : 0xffffffff));
        }
        a.findViewById(R.id.left_drawer).setBackgroundColor(value(2));
        for (int id : new int[]{R.id.settings_button, R.id.new_shelf_button})
            ((ImageView) a.findViewById(id)).setColorFilter(value(4));
        for (int id : new int[]{R.id.new_session_button, R.id.toggle_keyboard_button})
            ((TextView) a.findViewById(id)).setTextColor(value(4));
        ListView list = a.findViewById(R.id.terminal_sessions_list);
        int height = list.getDividerHeight();
        list.setDivider(new ColorDrawable(accent(0xff282828)));
        list.setDividerHeight(height);
        list.invalidateViews();
        a.library.recent.invalidateViews();
        a.findViewById(R.id.status_row).setBackgroundColor(bar(0xff101010));
        for (int id : new int[]{R.id.status_title, R.id.writer_status})
            ((TextView) a.findViewById(id)).setTextColor(label(0xffcccccc));
        a.bar.applyColors();
        // The root draws behind both transparent system bars in edge-to-edge mode.
        boolean lightPage = ColorUtils.calculateLuminance(page) > 0.179;
        androidx.core.view.WindowInsetsControllerCompat controller =
            WindowCompat.getInsetsController(a.getWindow(), root);
        controller.setAppearanceLightStatusBars(lightPage);
        controller.setAppearanceLightNavigationBars(ColorUtils.calculateLuminance(bar) > 0.179);
    }

    int deskInk() { return originalOr(1, 0xffffffff); }
}
