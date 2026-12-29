package com.tertap.app.writer;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.tertap.app.R;
import java.util.Locale;

final class AppLanguage {
    static final String KEY = "appLanguage";
    static final String SYSTEM = "system";
    private static final String[] VALUES = {SYSTEM, "tr", "en"};
    private static final int[] LABELS = {R.string.system_language, R.string.turkish, R.string.english};

    private AppLanguage() {}

    static Locale resolve(String preference, Locale system) {
        String language = SYSTEM.equals(preference) ? system.getLanguage() : preference;
        return "tr".equals(language) ? new Locale("tr", "TR") : Locale.US;
    }

    @SuppressWarnings("deprecation")
    static Locale locale(Context context) {
        // Configuration.locale is the primary locale also on API 21-23.
        return context.getResources().getConfiguration().locale;
    }

    static boolean isTurkish(Context context) {
        return "tr".equals(locale(context).getLanguage());
    }

    static Context wrap(Context base) {
        String preference = base.getSharedPreferences("writer", Context.MODE_PRIVATE).getString(KEY, SYSTEM);
        Configuration delta = FontScaleGuard.overrides(base.getResources().getConfiguration());
        delta.setLocale(resolve(preference, locale(base)));
        return base.createConfigurationContext(delta);
    }

    static void show(WriterActivity owner) {
        owner.hideKeyboard();
        LinearLayout list = owner.form();
        AlertDialog dialog = owner.dialog(owner.getString(R.string.language))
            .setView(owner.scroll(list)).setPositiveButton(R.string.ok, null).create();
        String current = owner.prefs.getString(KEY, SYSTEM);
        for (int i = 0; i < VALUES.length; i++) {
            String language = VALUES[i];
            boolean active = language.equals(current);
            if (i != 0) {
                View rule = new View(list.getContext());
                rule.setBackgroundColor(0xff2a2a2a);
                list.addView(rule, -1, owner.dp(1));
            }
            TextView row = new TextView(list.getContext());
            row.setText((active ? owner.getString(R.string.selected) : "") + owner.getString(LABELS[i]));
            row.setSelected(active);
            row.setFocusable(true);
            row.setTypeface(Typeface.MONOSPACE);
            row.setTextSize(16);
            row.setTextColor(Color.WHITE);
            if (active) row.setBackgroundColor(0xff262626);
            int pad = owner.dp(10);
            row.setPadding(pad, pad, pad, pad);
            row.setMinHeight(owner.dp(48));
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setOnClickListener(v -> {
                if (!active && !owner.saves.flush()) return;
                dialog.dismiss();
                if (active) return;
                owner.prefs.edit().putString(KEY, language).apply();
                owner.recreate();
            });
            list.addView(row, -1, -2);
        }
        dialog.setOnDismissListener(d -> owner.hideKeyboard());
        dialog.show();
    }
}
