package com.arafat.multimuse;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.os.Bundle;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Colours, sizes and small helpers shared by every screen. */
abstract class BaseActivity extends Activity {
    static final int ACCENT = 0xFF1F4E5F;
    static final int[] BADGES = {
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
        paintBars(bg);
    }

    static boolean isLight(int c) {
        return (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000 > 140;
    }

    /** Gives the phone's own bars the colour of the screen, so that the app fills it edge to edge. */
    void paintBars(int c) {
        getWindow().setStatusBarColor(c);
        getWindow().setNavigationBarColor(c);
        getWindow().getDecorView().setSystemUiVisibility(isLight(c)
            ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0);
    }

    // ---- an icon on the phone's home screen for one account

    private ShortcutInfo shortcut(Account a) {
        int size = dp(108);
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(badgeColor(a));
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(size * 0.3f);
        p.setFakeBoldText(true);
        c.drawText(badgeText(a), size / 2f, size / 2f - (p.ascent() + p.descent()) / 2, p);
        return new ShortcutInfo.Builder(this, a.id).setShortLabel(a.name)
            .setIcon(Icon.createWithAdaptiveBitmap(b))
            .setIntent(new Intent(Intent.ACTION_VIEW, null, this, BrowserActivity.class).putExtra("id", a.id)).build();
    }

    void pin(Account a) {
        ShortcutManager m = getSystemService(ShortcutManager.class);
        if (m == null || !m.isRequestPinShortcutSupported() || !m.requestPinShortcut(shortcut(a), null)) {
            toast("এই ফোনের home screen-এ icon বসানো যায় না");
        }
    }

    /** Keeps the icon's name right after a rename. Does nothing when there is no icon. */
    void renamePin(Account a) {
        ShortcutManager m = getSystemService(ShortcutManager.class);
        if (m != null) m.updateShortcuts(Collections.singletonList(shortcut(a)));
    }

    void removePin(Account a) {
        ShortcutManager m = getSystemService(ShortcutManager.class);
        if (m != null) m.disableShortcuts(Collections.singletonList(a.id), "এই account মুছে ফেলা হয়েছে");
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

    ImageView icon(int drawable, String description, View.OnClickListener l) {
        ImageView i = new ImageView(this);
        i.setImageResource(drawable);
        i.setColorFilter(text);
        i.setScaleType(ImageView.ScaleType.CENTER);
        i.setContentDescription(description);
        i.setOnClickListener(l);
        return i;
    }

    private View dot(int color, int edge) {
        View v = new View(this);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        d.setStroke(dp(2), edge);
        v.setBackground(d);
        return v;
    }

    /** The badge with its ring (limit left), a red dot (new reply) and a green dot (running now). */
    FrameLayout fullBadge(Store store, Account a, int size, int behind) {
        FrameLayout f = new FrameLayout(this);
        int left = store.left(a.id);
        if (left >= 0) f.setBackground(new Ring(left, line, dp(3)));
        TextView b = label("", size * 2 / 5, 0xFFFFFFFF);
        paintBadge(b, a);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -1);
        p.setMargins(dp(5), dp(5), dp(5), dp(5));
        f.addView(b, p);
        int d = dp(Math.max(13, size / 4));
        if (store.unread(a.id)) {
            View v = dot(0xFFE0342B, behind);
            v.setContentDescription(a.name + " নতুন উত্তর");
            f.addView(v, new FrameLayout.LayoutParams(d, d, Gravity.TOP | Gravity.END));
        }
        if (BrowserActivity.isLive(a.id)) {
            f.addView(dot(0xFF2E9E5B, behind), new FrameLayout.LayoutParams(d, d, Gravity.BOTTOM | Gravity.END));
        }
        return f;
    }

    /** One account in the menu that fills the screen. */
    View tile(Store store, Account a, boolean current, View.OnClickListener more) {
        FrameLayout cell = new FrameLayout(this);
        cell.setBackground(box(card, current ? strong : 0, 20));
        LinearLayout in = new LinearLayout(this);
        in.setOrientation(LinearLayout.VERTICAL);
        in.setGravity(Gravity.CENTER_HORIZONTAL);
        in.setPadding(dp(6), dp(14), dp(6), dp(10));
        in.addView(fullBadge(store, a, 62, card), new LinearLayout.LayoutParams(dp(62), dp(62)));
        TextView n = label(a.name, 15, current ? strong : text);
        n.setGravity(Gravity.CENTER);
        n.setSingleLine(true);
        n.setEllipsize(TextUtils.TruncateAt.END);
        n.setPadding(0, dp(7), 0, 0);
        in.addView(n, new LinearLayout.LayoutParams(-1, -2));
        int left = store.left(a.id);
        TextView s = label(a.remindAt != 0 ? "⏰ " + DateUtils.formatDateTime(this, a.remindAt, DateUtils.FORMAT_SHOW_TIME)
            : left >= 0 ? String.format(new Locale("bn"), "%d%% বাকি", left)
            : a.group.isEmpty() ? "নতুন" : a.group, 12, sub);
        if (left < 0 && a.remindAt == 0 && a.group.isEmpty() && a.lastOpened != 0) {
            s.setText(System.currentTimeMillis() - a.lastOpened < DateUtils.MINUTE_IN_MILLIS ? "এইমাত্র"
                : DateUtils.getRelativeTimeSpanString(a.lastOpened, System.currentTimeMillis(),
                    DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE));
        }
        s.setGravity(Gravity.CENTER);
        s.setSingleLine(true);
        in.addView(s, new LinearLayout.LayoutParams(-1, -2));
        cell.addView(in, new FrameLayout.LayoutParams(-1, -2));
        if (more != null) {
            TextView m = label("⋮", 20, sub);
            m.setGravity(Gravity.CENTER);
            m.setContentDescription(a.name + " মেনু");
            m.setOnClickListener(more);
            cell.addView(m, new FrameLayout.LayoutParams(dp(34), dp(40), Gravity.TOP | Gravity.END));
        }
        return cell;
    }

    GridView tiles() {
        GridView g = new GridView(this);
        g.setNumColumns(Math.max(3, getResources().getConfiguration().screenWidthDp / 125));
        g.setHorizontalSpacing(dp(8));
        g.setVerticalSpacing(dp(8));
        g.setSelector(new ColorDrawable(Color.TRANSPARENT));
        g.setClipToPadding(false);
        g.setVerticalScrollBarEnabled(false);
        return g;
    }

    // ---- one text for several accounts: the app puts it in, the person sends it

    void sendToMany(String start) {
        EditText e = new EditText(this);
        e.setHint("কী লিখে পাঠাবেন?");
        e.setMinLines(4);
        e.setMaxLines(10);
        e.setGravity(Gravity.TOP);
        e.setText(start);
        new AlertDialog.Builder(this).setTitle("অনেক account-এ পাঠান").setView(e).setNegativeButton("বাতিল", null)
            .setPositiveButton("Account বাছুন", (d, w) -> {
                String t = e.getText().toString().trim();
                if (t.isEmpty()) toast("লেখা খালি"); else chooseMany(t);
            }).show();
    }

    private void chooseMany(String t) {
        List<Account> all = new Store(this).load();
        if (all.isEmpty()) { toast("আগে একটা account যোগ করুন"); return; }
        String[] names = new String[all.size()];
        boolean[] on = new boolean[all.size()];
        for (int i = 0; i < names.length; i++) names[i] = all.get(i).name;
        new AlertDialog.Builder(this).setTitle("কোন কোন account?").setMultiChoiceItems(names, on, (d, i, x) -> on[i] = x)
            .setNegativeButton("বাতিল", null)
            .setPositiveButton("শুরু করুন", (d, w) -> {
                ArrayList<String> ids = new ArrayList<>();
                for (int i = 0; i < on.length; i++) if (on[i]) ids.add(all.get(i).id);
                if (ids.isEmpty()) { toast("কোনো account বাছেননি"); return; }
                startActivity(new Intent(this, BrowserActivity.class).putExtra("id", ids.get(0))
                    .putStringArrayListExtra("queue", ids).putExtra("text", t)
                    .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
            }).show();
    }

    /** The coloured circle with an account's number or first letter. */
    void paintBadge(TextView t, Account a) {
        GradientDrawable c = new GradientDrawable();
        c.setShape(GradientDrawable.OVAL);
        c.setColor(badgeColor(a));
        t.setBackground(c);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(0xFFFFFFFF);
        t.setText(badgeText(a));
    }

    private static int badgeColor(Account a) { return a.color != 0 ? a.color : BADGES[Math.floorMod(a.id.hashCode(), BADGES.length)]; }

    private static String badgeText(Account a) {
        if (!a.icon.isEmpty()) return a.icon;
        // "Muse 07" is easier to spot by its number than by the same M on every account.
        String[] words = a.name.trim().split("\\s+");
        String last = words[words.length - 1];
        return words.length > 1 && last.matches("\\d{1,3}") ? last
            : a.name.substring(0, a.name.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT);
    }
}
