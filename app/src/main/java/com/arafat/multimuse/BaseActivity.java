package com.arafat.multimuse;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Locale;

/** Colours, sizes and small helpers shared by every screen. */
abstract class BaseActivity extends Activity {
    static final int ACCENT = 0xFF1F4E5F;
    private static final int[] BADGES = {
        0xFF1F4E5F, 0xFFB5523B, 0xFF4F6D3A, 0xFF6B4E8E, 0xFFA8751A, 0xFF2F6DA8, 0xFF9C3D6B, 0xFF4A4A4A };

    boolean dark;
    int bg, card, text, sub, line, strong;

    @Override protected void onCreate(Bundle b) {
        dark = wantsDark();
        setTheme(dark ? R.style.AppThemeDark : R.style.AppTheme);
        super.onCreate(b);
        bg = dark ? 0xFF11181B : 0xFFF1F5F6;
        card = dark ? 0xFF1C272B : 0xFFFFFFFF;
        text = dark ? 0xFFECF2F3 : 0xFF1D2629;
        sub = dark ? 0xFFA3B3B8 : 0xFF5A6A70;
        line = dark ? 0xFF33444A : 0xFFD5DFE2;
        strong = dark ? 0xFF8CCBD6 : ACCENT;
    }

    SharedPreferences settings() { return getSharedPreferences("settings", Context.MODE_PRIVATE); }

    /** 0 follows the phone, 1 is light, 2 is dark. */
    boolean wantsDark() {
        int mode = settings().getInt("theme", 0);
        if (mode != 0) return mode == 2;
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
            == Configuration.UI_MODE_NIGHT_YES;
    }

    int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    GradientDrawable box(int fill, int stroke, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radius));
        if (stroke != 0) g.setStroke(dp(1), stroke);
        return g;
    }

    TextView label(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    /** The coloured circle with a tab's first letter. */
    void paintBadge(TextView t, Account a) {
        GradientDrawable c = new GradientDrawable();
        c.setShape(GradientDrawable.OVAL);
        c.setColor(BADGES[Math.floorMod(a.id.hashCode(), BADGES.length)]);
        t.setBackground(c);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(0xFFFFFFFF);
        // "Muse 07" is easier to spot by its number than by the same M on every tab.
        String[] words = a.name.trim().split("\\s+");
        String last = words[words.length - 1];
        t.setText(words.length > 1 && last.matches("\\d{1,3}") ? last
            : a.name.substring(0, a.name.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT));
    }
}
