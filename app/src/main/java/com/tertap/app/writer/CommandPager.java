package com.tertap.app.writer;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import androidx.viewpager.widget.ViewPager;

/** Also allow a rightward swipe from the first page, where ViewPager stops at its edge. */
public final class CommandPager extends ViewPager {
    private float x, y;
    private boolean fromKeys;

    public CommandPager(Context context, AttributeSet attrs) { super(context, attrs); }

    // The parent is already inset for the keyboard. Reserve 28 + 44 dp for
    // suggestions and input when landscape or split-screen leaves little space.
    private final OnLayoutChangeListener resize = (v, l, t, r, b, ol, ot, or, ob) -> {
        float density = getResources().getDisplayMetrics().density;
        int height = Math.round(((b - t) < 320 * density ? 72 : 84) * density);
        ViewGroup.LayoutParams params = getLayoutParams();
        if (params.height != height) {
            params.height = height;
            post(this::requestLayout);
        }
    };

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        ((View) getParent()).addOnLayoutChangeListener(resize);
    }

    @Override protected void onDetachedFromWindow() {
        ((View) getParent()).removeOnLayoutChangeListener(resize);
        super.onDetachedFromWindow();
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            x = event.getX();
            y = event.getY();
            fromKeys = getCurrentItem() == 0;
        } else if (event.getActionMasked() == MotionEvent.ACTION_UP && fromKeys) {
            float dx = event.getX() - x;
            if (dx > getWidth() / 6f && dx > Math.abs(event.getY() - y)) {
                MotionEvent cancel = MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
                setCurrentItem(1);
                return true;
            }
        }
        return super.dispatchTouchEvent(event);
    }
}
