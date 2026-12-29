package com.tertap.app.writer;

import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.widget.TextView;
import androidx.core.widget.TextViewCompat;

final class FontScaleGuard {
    static final float MIN_FONT_SCALE = 0.90f;
    static final float MAX_FONT_SCALE = 1.45f;

    private FontScaleGuard() {}

    // Override only typography. Locale, density, orientation and night mode stay inherited.
    static Configuration overrides(Configuration system) {
        Configuration delta = new Configuration();
        delta.fontScale = Math.max(MIN_FONT_SCALE, Math.min(MAX_FONT_SCALE, system.fontScale));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) delta.fontWeightAdjustment = 0;
        return delta;
    }

    static Context wrap(Context base) {
        return base.createConfigurationContext(overrides(base.getResources().getConfiguration()));
    }

    static void fitAction(TextView label) {
        label.setMaxLines(1);
        label.setHorizontallyScrolling(false);
        label.setEllipsize(TextUtils.TruncateAt.END);
        // The drawer can leave only 60dp for the longest action on a 320dp screen.
        int minimum = Math.max(1, Math.round(5 * label.getResources().getDisplayMetrics().density));
        int maximum = Math.round(label.getTextSize());
        if (Build.VERSION.SDK_INT < 27) {
            // TextViewCompat cannot auto-size platform Buttons on these releases.
            label.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                int width = r - l - label.getCompoundPaddingLeft() - label.getCompoundPaddingRight();
                if (width <= 0 || label.length() == 0) return;
                android.text.TextPaint paint = new android.text.TextPaint(label.getPaint());
                int size = maximum;
                paint.setTextSize(size);
                while (size > minimum && paint.measureText(label.getText().toString()) > width) {
                    paint.setTextSize(--size);
                }
                if (label.getTextSize() != size) label.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
            });
        } else if (maximum > minimum) {
            TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                label, minimum, maximum, 1, TypedValue.COMPLEX_UNIT_PX);
        }
    }
}
