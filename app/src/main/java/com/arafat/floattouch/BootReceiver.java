package com.arafat.floattouch;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        String a = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(a) && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) return;
        if (!Prefs.getBool(c, Prefs.ENABLED, false)) return;
        if (Intent.ACTION_BOOT_COMPLETED.equals(a) && !Prefs.getBool(c, Prefs.BOOT, true)) return;
        if (!Settings.canDrawOverlays(c)) return;
        try {
            c.startForegroundService(new Intent(c, FloatingService.class));
        } catch (Exception ignored) { }
    }
}
