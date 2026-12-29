package com.tertap.app.writer;

import com.tertap.app.R;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.Locale;

final class ColorsDialog {
    private static final int[] LABELS = {R.string.page_background, R.string.page_text, R.string.menu_color,
        R.string.toolbar_color, R.string.menu_text, R.string.accent_color};
    private final WriterActivity owner;
    private final EditText[] fields = new EditText[LABELS.length];
    private final GradientDrawable[] samples = new GradientDrawable[LABELS.length];
    private boolean refreshing;

    ColorsDialog(WriterActivity owner) { this.owner = owner; }

    void show() {
        owner.hideKeyboard();
        LinearLayout box = owner.form();
        LinearLayout buttons = new LinearLayout(box.getContext());
        box.addView(buttons, -1, -2);
        for (boolean white : new boolean[]{false, true}) {
            Button preset = new Button(box.getContext());
            preset.setText(white ? owner.getString(R.string.preset_light) : owner.getString(R.string.preset_default));
            FontScaleGuard.fitAction(preset);
            preset.setOnClickListener(v -> {
                owner.colors.preset(white);
                refreshFields();
                owner.colors.apply(owner);
            });
            buttons.addView(preset, new LinearLayout.LayoutParams(0, -2, 1));
        }
        LinearLayout list = new LinearLayout(box.getContext());
        list.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < LABELS.length; i++) addRow(list, i);
        box.addView(owner.scroll(list), new LinearLayout.LayoutParams(-1, -2, 1));
        refreshFields();
        AlertDialog dialog = owner.dialog(owner.getString(R.string.colors)).setView(box)
            .setPositiveButton(owner.getString(R.string.ok), null).create();
        dialog.setOnDismissListener(d -> owner.hideKeyboard());
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE |
            WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.show();
    }

    private void refreshFields() {
        refreshing = true;
        for (int i = 0; i < fields.length; i++) {
            int color = owner.colors.value(i);
            samples[i].setColor(color);
            fields[i].setText(String.format(Locale.ROOT, "#%06X", color & 0xffffff));
        }
        refreshing = false;
    }

    private void addRow(LinearLayout list, int i) {
        LinearLayout row = new LinearLayout(list.getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(owner.dp(52));
        TextView name = owner.library.label(owner.getString(LABELS[i]), 13);
        name.setPadding(0, owner.dp(4), owner.dp(4), owner.dp(4));
        row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));

        View sample = new View(list.getContext());
        samples[i] = new GradientDrawable();
        samples[i].setStroke(owner.dp(1), 0xff999999);
        sample.setBackground(samples[i]);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(owner.dp(20), owner.dp(20));
        params.rightMargin = owner.dp(6);
        row.addView(sample, params);

        EditText input = fields[i] = new EditText(list.getContext());
        input.setId(View.generateViewId());
        name.setLabelFor(input.getId());
        input.setSingleLine();
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS |
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        input.setTypeface(Typeface.MONOSPACE);
        input.setTextColor(Color.WHITE);
        input.setTextSize(15);
        input.setMinHeight(owner.dp(48));
        input.setEms(6);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});
        input.setSelectAllOnFocus(true);
        input.setOnClickListener(v -> owner.keyboard(v));
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable s) {
                if (refreshing || !owner.colors.update(i, s.toString())) return;
                samples[i].setColor(owner.colors.value(i));
                owner.colors.apply(owner);
            }
        });
        row.addView(input);
        list.addView(row, -1, -2);
    }
}
