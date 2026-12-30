package com.orhanonder.iptvo;

import android.app.Activity;
import android.provider.Settings;
import android.view.WindowManager;

/** Yalnızca uygulamanın ekran parlaklığı; telefonun ayarına dokunmaz. */
final class Light {
    static float get(Activity a) {
        float b = a.getWindow().getAttributes().screenBrightness;
        return b >= 0 ? b : Math.min(1f, Settings.System.getInt(a.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128) / 255f);
    }
    static float set(Activity a, float v) {
        v = Math.max(0.01f, Math.min(1f, v));
        WindowManager.LayoutParams p = a.getWindow().getAttributes();
        p.screenBrightness = v;
        a.getWindow().setAttributes(p);
        return v;
    }
}
