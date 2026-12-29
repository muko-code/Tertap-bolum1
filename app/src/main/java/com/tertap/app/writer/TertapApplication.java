package com.tertap.app.writer;

import android.app.Application;
import android.content.Context;

public final class TertapApplication extends Application {
    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(FontScaleGuard.wrap(base));
    }
}
