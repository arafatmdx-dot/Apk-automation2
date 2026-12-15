package com.arafat.floattouch;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class SettingsActivity extends Activity {
    private BubbleView preview;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(UI.BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = UI.dp(this, 16);
        root.setPadding(p, p, p, p);
        sv.addView(root);
        setContentView(sv);

        // ---- preview
        FrameLayout pv = new FrameLayout(this);
        pv.setBackgroundColor(0xFF1E2A3A);
        preview = new BubbleView(this);
        pv.addView(preview, new FrameLayout.LayoutParams(10, 10, Gravity.CENTER));
        root.addView(pv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, UI.dp(this, 130)));
        updatePreview();

        // ---- look
        LinearLayout look = section(root, "বাটনের চেহারা");
        seek(look, "সাইজ", 40, 90, Prefs.SIZE, Prefs.DEF_SIZE, " dp");
        seek(look, "স্বচ্ছতা (ব্যবহারের সময়)", 30, 100, Prefs.OPACITY, Prefs.DEF_OPACITY, "%");
        seek(look, "আবছা অবস্থায় স্বচ্ছতা", 10, 100, Prefs.IDLE, Prefs.DEF_IDLE, "%");
        seek(look, "কত সেকেন্ড পর আবছা হবে", 1, 10, Prefs.DELAY, Prefs.DEF_DELAY, " সেকেন্ড");

        TextView colorTv = row(look, "রং", colorName(Prefs.getInt(this, Prefs.COLOR, Prefs.DEF_COLOR)));
        ((View) colorTv.getParent()).setOnClickListener(v -> pickColor(colorTv));
        TextView styleTv = row(look, "আইকন", BubbleView.STYLE_NAMES[safeStyle()]);
        ((View) styleTv.getParent()).setOnClickListener(v -> pickStyle(styleTv));

        // ---- gestures
        LinearLayout ges = section(root, "ট্যাপ করলে কী হবে");
        gestureRow(ges, "এক ট্যাপ", Prefs.TAP);
        gestureRow(ges, "ডাবল ট্যাপ", Prefs.DOUBLE);
        gestureRow(ges, "লং-প্রেস", Prefs.LONG);

        // ---- menu
        LinearLayout menu = section(root, "মেনু ও শর্টকাট");
        TextView menuTv = row(menu, "মেনুর বাটন", Prefs.getList(this, Prefs.MENU, Prefs.DEF_MENU).size() + "টা বাটন");
        ((View) menuTv.getParent()).setOnClickListener(v -> pickMenu(menuTv));
        TextView favTv = row(menu, "প্রিয় অ্যাপ (⭐ মেনু)", Prefs.getList(this, Prefs.FAV, "").size() + "টা অ্যাপ");
        ((View) favTv.getParent()).setOnClickListener(v -> pickApps(Prefs.FAV, "প্রিয় অ্যাপ বাছুন (সর্বোচ্চ ৮টা)", 8, favTv));

        // ---- behaviour
        LinearLayout beh = section(root, "অন্যান্য");
        TextView hideTv = row(beh, "যেসব অ্যাপে বাটন লুকাবে", Prefs.getList(this, Prefs.HIDE, "").size() + "টা অ্যাপ");
        ((View) hideTv.getParent()).setOnClickListener(v -> pickApps(Prefs.HIDE, "এসব অ্যাপ খোলা থাকলে বাটন লুকাবে", 0, hideTv));
        TextView hideNote = UI.text(this, "এটা কাজ করার জন্য Accessibility চালু থাকতে হবে।", 12, 0xFF7A8290, false);
        beh.addView(hideNote);

        Switch boot = new Switch(this);
        boot.setText("ফোন চালু হলে নিজে থেকে চালু হবে");
        boot.setTextSize(15);
        boot.setTextColor(0xFF1B2330);
        boot.setChecked(Prefs.getBool(this, Prefs.BOOT, true));
        boot.setOnCheckedChangeListener((btn, on) -> Prefs.putBool(this, Prefs.BOOT, on));
        beh.addView(boot, UI.margins(this, 14));

        TextView notifNote = UI.text(this,
                "নোটিফিকেশন প্যানেল থেকেও বাটন লুকানো/দেখানো আর বন্ধ করা যায়।", 12, 0xFF7A8290, false);
        beh.addView(notifNote, UI.margins(this, 10));

        TextView reset = UI.text(this, "↺  বাটনের অবস্থান আগের জায়গায় ফেরান", 14, UI.ACCENT, true);
        reset.setPadding(0, UI.dp(this, 14), 0, UI.dp(this, 4));
        reset.setOnClickListener(v -> {
            Prefs.putInt(this, Prefs.X, -1);
            Prefs.putInt(this, Prefs.Y, UI.dp(this, 250));
            reload();
            Toast.makeText(this, "অবস্থান ঠিক করা হলো", Toast.LENGTH_SHORT).show();
        });
        beh.addView(reset);

        root.addView(UI.footer(this, "Created by: Ararat.mdx@gmail.com"));
    }

    // ---------------------------------------------------------------- building blocks

    private LinearLayout section(LinearLayout root, String title) {
        TextView t = UI.text(this, title, 14, 0xFF5A6474, true);
        t.setPadding(UI.dp(this, 4), 0, 0, UI.dp(this, 6));
        root.addView(t, UI.margins(this, 20));
        LinearLayout card = UI.card(this);
        root.addView(card);
        return card;
    }

    private TextView row(LinearLayout parent, String title, String value) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, UI.dp(this, 12), 0, UI.dp(this, 12));
        r.setClickable(true);
        TextView t = UI.text(this, title, 15, 0xFF1B2330, false);
        r.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView v = UI.text(this, value, 14, UI.ACCENT, true);
        v.setGravity(Gravity.END);
        r.addView(v);
        TextView arrow = UI.text(this, "  ›", 18, 0xFFB0B7C3, false);
        r.addView(arrow);
        parent.addView(r);
        return v;
    }

    private void seek(LinearLayout parent, String title, int min, int max, String key, int def, String unit) {
        int cur = Math.max(min, Math.min(max, Prefs.getInt(this, key, def)));
        TextView t = UI.text(this, title + ": " + cur + unit, 14.5f, 0xFF1B2330, false);
        t.setPadding(0, UI.dp(this, 8), 0, 0);
        parent.addView(t);
        SeekBar sb = new SeekBar(this);
        sb.setMax(max - min);
        sb.setProgress(cur - min);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                int val = progress + min;
                t.setText(title + ": " + val + unit);
                Prefs.putInt(SettingsActivity.this, key, val);
                updatePreview();
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) { }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                reload();
            }
        });
        parent.addView(sb);
    }

    private void gestureRow(LinearLayout parent, String title, String key) {
        TextView tv = row(parent, title, Actions.full(Prefs.action(this, key)));
        ((View) tv.getParent()).setOnClickListener(v -> pickAction(title, key, tv));
    }

    private int safeStyle() {
        int s = Prefs.getInt(this, Prefs.STYLE, 0);
        return (s < 0 || s >= BubbleView.STYLE_NAMES.length) ? 0 : s;
    }

    private String colorName(int color) {
        for (int i = 0; i < BubbleView.COLORS.length; i++) {
            if (BubbleView.COLORS[i] == color) return BubbleView.COLOR_NAMES[i];
        }
        return "কাস্টম";
    }

    private void updatePreview() {
        int size = UI.dp(this, Prefs.getInt(this, Prefs.SIZE, Prefs.DEF_SIZE));
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) preview.getLayoutParams();
        lp.width = size;
        lp.height = size;
        preview.setLayoutParams(lp);
        preview.set(Prefs.getInt(this, Prefs.COLOR, Prefs.DEF_COLOR), safeStyle());
        preview.setAlpha(Prefs.getInt(this, Prefs.OPACITY, Prefs.DEF_OPACITY) / 100f);
    }

    private void reload() {
        updatePreview();
        if (FloatingService.isRunning()) {
            startService(new Intent(this, FloatingService.class).setAction(FloatingService.ACTION_RELOAD));
        }
    }

    // ---------------------------------------------------------------- pickers

    private void pickColor(TextView tv) {
        CharSequence[] items = new CharSequence[BubbleView.COLORS.length];
        int cur = -1;
        int now = Prefs.getInt(this, Prefs.COLOR, Prefs.DEF_COLOR);
        for (int i = 0; i < items.length; i++) {
            SpannableString s = new SpannableString("●  " + BubbleView.COLOR_NAMES[i]);
            s.setSpan(new ForegroundColorSpan(BubbleView.COLORS[i]), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            items[i] = s;
            if (BubbleView.COLORS[i] == now) cur = i;
        }
        new AlertDialog.Builder(this)
                .setTitle("বাটনের রং")
                .setSingleChoiceItems(items, cur, (d, w) -> {
                    Prefs.putInt(this, Prefs.COLOR, BubbleView.COLORS[w]);
                    tv.setText(BubbleView.COLOR_NAMES[w]);
                    reload();
                    d.dismiss();
                })
                .show();
    }

    private void pickStyle(TextView tv) {
        new AlertDialog.Builder(this)
                .setTitle("আইকনের ধরন")
                .setSingleChoiceItems(BubbleView.STYLE_NAMES, safeStyle(), (d, w) -> {
                    Prefs.putInt(this, Prefs.STYLE, w);
                    tv.setText(BubbleView.STYLE_NAMES[w]);
                    reload();
                    d.dismiss();
                })
                .show();
    }

    private void pickAction(String title, String key, TextView tv) {
        String[] ids = Actions.ALL;
        String[] labels = new String[ids.length];
        String cur = Prefs.action(this, key);
        int sel = 0;
        for (int i = 0; i < ids.length; i++) {
            labels[i] = Actions.full(ids[i]);
            if (ids[i].equals(cur)) sel = i;
        }
        new AlertDialog.Builder(this)
                .setTitle(title + " করলে")
                .setSingleChoiceItems(labels, sel, (d, w) -> {
                    Prefs.putStr(this, key, ids[w]);
                    tv.setText(labels[w]);
                    d.dismiss();
                })
                .show();
    }

    private void pickMenu(TextView tv) {
        String[] ids = Actions.menuChoices();
        String[] labels = new String[ids.length];
        boolean[] checked = new boolean[ids.length];
        List<String> cur = Prefs.getList(this, Prefs.MENU, Prefs.DEF_MENU);
        for (int i = 0; i < ids.length; i++) {
            labels[i] = Actions.full(ids[i]);
            checked[i] = cur.contains(ids[i]);
        }
        new AlertDialog.Builder(this)
                .setTitle("মেনুতে কী কী থাকবে (সর্বোচ্চ ৯টা)")
                .setMultiChoiceItems(labels, checked, (d, w, isChecked) -> checked[w] = isChecked)
                .setPositiveButton("ঠিক আছে", (d, w) -> {
                    List<String> sel = new ArrayList<>();
                    for (int i = 0; i < ids.length; i++) if (checked[i]) sel.add(ids[i]);
                    if (sel.isEmpty()) {
                        Toast.makeText(this, "অন্তত একটা বাটন রাখুন", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (sel.size() > 9) {
                        sel = new ArrayList<>(sel.subList(0, 9));
                        Toast.makeText(this, "৯টার বেশি রাখা যায় না — প্রথম ৯টা রাখা হলো", Toast.LENGTH_LONG).show();
                    }
                    Prefs.putList(this, Prefs.MENU, sel);
                    tv.setText(sel.size() + "টা বাটন");
                })
                .setNegativeButton("বাতিল", null)
                .show();
    }

    private static class AppItem {
        final String label, pkg;
        AppItem(String label, String pkg) { this.label = label; this.pkg = pkg; }
    }

    private void pickApps(String key, String title, int max, TextView tv) {
        Toast.makeText(this, "অ্যাপের তালিকা আসছে…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            PackageManager pm = getPackageManager();
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> ris = pm.queryIntentActivities(i, 0);
            List<AppItem> apps = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (ResolveInfo ri : ris) {
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(getPackageName()) || !seen.add(pkg)) continue;
                apps.add(new AppItem(ri.loadLabel(pm).toString(), pkg));
            }
            Collections.sort(apps, (a, b) -> a.label.toLowerCase(Locale.ROOT).compareTo(b.label.toLowerCase(Locale.ROOT)));
            runOnUiThread(() -> showAppDialog(key, title, max, tv, apps));
        }).start();
    }

    private void showAppDialog(String key, String title, int max, TextView tv, List<AppItem> apps) {
        if (isFinishing()) return;
        List<String> cur = Prefs.getList(this, key, "");
        String[] labels = new String[apps.size()];
        boolean[] checked = new boolean[apps.size()];
        for (int i = 0; i < apps.size(); i++) {
            labels[i] = apps.get(i).label;
            checked[i] = cur.contains(apps.get(i).pkg);
        }
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMultiChoiceItems(labels, checked, (d, w, isChecked) -> checked[w] = isChecked)
                .setPositiveButton("ঠিক আছে", (d, w) -> {
                    List<String> sel = new ArrayList<>();
                    for (int i = 0; i < apps.size(); i++) if (checked[i]) sel.add(apps.get(i).pkg);
                    if (max > 0 && sel.size() > max) {
                        sel = new ArrayList<>(sel.subList(0, max));
                        Toast.makeText(this, max + "টার বেশি রাখা যায় না — প্রথম " + max + "টা রাখা হলো",
                                Toast.LENGTH_LONG).show();
                    }
                    Prefs.putList(this, key, sel);
                    tv.setText(sel.size() + "টা অ্যাপ");
                    reload();
                })
                .setNegativeButton("বাতিল", null)
                .show();
    }
}
