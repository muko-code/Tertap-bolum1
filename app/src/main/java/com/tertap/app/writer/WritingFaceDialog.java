package com.tertap.app.writer;

import com.tertap.app.R;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.tertap.core.typography.FontMode;
import com.tertap.core.typography.FontState;
import com.tertap.core.typography.TertapTypography;

final class WritingFaceDialog {
    static void show(WriterActivity owner) {
        owner.hideKeyboard();
        LinearLayout list = owner.form();
        AlertDialog dialog = owner.dialog(owner.getString(R.string.font)).setView(owner.scroll(list))
            .setPositiveButton(owner.getString(R.string.ok), null).create();
        FontState preview = new FontState(FontMode.BOOK, 19f, true, TertapTypography.DEFAULT_WDTH);
        for (WritingFace face : WritingFace.values()) {
            boolean active = owner.fontMode == FontMode.BOOK && owner.fonts.getFace() == face;
            LinearLayout row = new LinearLayout(list.getContext());
            row.setOrientation(LinearLayout.VERTICAL);
            int pad = owner.dp(10);
            row.setPadding(pad, pad, pad, pad);
            row.setFocusable(true);
            row.setSelected(active);
            if (active) row.setBackgroundColor(0xff262626);

            TextView name = new TextView(row.getContext());
            name.setText(face.getTitle());
            name.setTextSize(19);
            name.setTextColor(Color.WHITE);
            new TertapFontManager(owner, face).applyToTextView(name, preview);
            row.addView(name, -1, -2);

            TextView description = new TextView(row.getContext());
            description.setTypeface(Typeface.MONOSPACE);
            description.setTextSize(12);
            description.setTextColor(0xffcccccc);
            description.setText((active ? owner.getString(R.string.selected) : "") + owner.getString(face.getDescription()));
            row.addView(description, -1, -2);
            row.setOnClickListener(v -> {
                owner.selectWritingFace(FontMode.BOOK, face);
                dialog.dismiss();
            });
            if (list.getChildCount() > 0) {
                View rule = new View(row.getContext());
                rule.setBackgroundColor(0xff2a2a2a);
                list.addView(rule, -1, owner.dp(1));
            }
            list.addView(row, -1, -2);
        }
        dialog.setOnDismissListener(d -> owner.hideKeyboard());
        dialog.show();
    }
}
