package com.tertap.app.writer;

import android.content.Context;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.LinearLayout;
import androidx.drawerlayout.widget.DrawerLayout;
import com.tertap.app.R;

/** Give the open library drawer priority over the keyboard when Back is pressed. */
public final class WriterRootView extends LinearLayout {
    public WriterRootView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override public boolean dispatchKeyEventPreIme(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            DrawerLayout drawer = findViewById(R.id.drawer_layout);
            if (drawer != null && drawer.isDrawerVisible(Gravity.START)) {
                if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled())
                    drawer.closeDrawers();
                return true;
            }
        }
        return super.dispatchKeyEventPreIme(event);
    }
}
