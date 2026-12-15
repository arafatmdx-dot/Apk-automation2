package com.arafat.floattouch;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.List;

public class Prefs {
    public static final String SIZE = "size";            // dp
    public static final String OPACITY = "opacity";      // %
    public static final String IDLE = "idle_opacity";    // %
    public static final String DELAY = "idle_delay";     // seconds
    public static final String COLOR = "color";
    public static final String STYLE = "style";
    public static final String TAP = "tap";
    public static final String DOUBLE = "double";
    public static final String LONG = "long";
    public static final String MENU = "menu";
    public static final String FAV = "fav";
    public static final String HIDE = "hide";
    public static final String BOOT = "boot";
    public static final String ENABLED = "enabled";
    public static final String X = "x";
    public static final String Y = "y";

    public static final int DEF_SIZE = 56;
    public static final int DEF_OPACITY = 90;
    public static final int DEF_IDLE = 45;
    public static final int DEF_DELAY = 3;
    public static final int DEF_COLOR = 0xFF2B2B2B;
    public static final String DEF_MENU = "BACK,HOME,RECENTS,NOTIFICATIONS,SCREENSHOT,LOCK,FLASHLIGHT,APPS,SETTINGS";

    public static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("floattouch", Context.MODE_PRIVATE);
    }

    public static int getInt(Context c, String k, int d) { return sp(c).getInt(k, d); }
    public static void putInt(Context c, String k, int v) { sp(c).edit().putInt(k, v).apply(); }
    public static String getStr(Context c, String k, String d) { return sp(c).getString(k, d); }
    public static void putStr(Context c, String k, String v) { sp(c).edit().putString(k, v).apply(); }
    public static boolean getBool(Context c, String k, boolean d) { return sp(c).getBoolean(k, d); }
    public static void putBool(Context c, String k, boolean v) { sp(c).edit().putBoolean(k, v).apply(); }

    public static List<String> getList(Context c, String k, String def) {
        String s = sp(c).getString(k, def);
        List<String> out = new ArrayList<>();
        if (s == null) return out;
        for (String x : s.split(",")) {
            String t = x.trim();
            if (!t.isEmpty()) out.add(t);
        }
        return out;
    }

    public static void putList(Context c, String k, List<String> l) {
        putStr(c, k, TextUtils.join(",", l));
    }

    /** Action assigned to a gesture key (TAP / DOUBLE / LONG). */
    public static String action(Context c, String key) {
        String def;
        if (TAP.equals(key)) def = "MENU";
        else if (DOUBLE.equals(key)) def = "HOME";
        else def = "SCREENSHOT";
        return getStr(c, key, def);
    }
}
