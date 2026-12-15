package com.arafat.floattouch;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private LinearLayout root;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(UI.BG);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = UI.dp(this, 18);
        root.setPadding(p, p, p, p);
        sv.addView(root);
        setContentView(sv);
    }

    @Override
    protected void onResume() {
        super.onResume();
        build();
    }

    private void build() {
        root.removeAllViews();

        TextView title = UI.text(this, "FloatTouch", 26, 0xFF1B2330, true);
        root.addView(title);
        root.addView(UI.text(this, "Created by Arafat", 14, 0xFF7A8290, false));

        // ---- start / stop
        boolean running = FloatingService.isRunning();
        LinearLayout status = UI.card(this);
        TextView st = UI.text(this, running ? "🟢 ফ্লোটিং বাটন চালু আছে" : "⚪ ফ্লোটিং বাটন বন্ধ আছে",
                17, 0xFF1B2330, true);
        status.addView(st);
        Button toggle = UI.button(this, running ? "বন্ধ করুন" : "চালু করুন",
                running ? 0xFFE53935 : 0xFF43A047);
        toggle.setOnClickListener(v -> toggleService());
        status.addView(toggle, UI.margins(this, 12));
        Button settings = UI.button(this, "⚙️  সেটিংস", UI.ACCENT);
        settings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        status.addView(settings, UI.margins(this, 10));
        root.addView(status, UI.margins(this, 18));

        // ---- permissions
        LinearLayout perms = UI.card(this);
        perms.addView(UI.text(this, "অনুমতি", 18, 0xFF1B2330, true));
        perms.addView(UI.text(this, "সব ফিচার কাজ করার জন্য নিচের অনুমতিগুলো দিন।", 13, 0xFF7A8290, false));

        permRow(perms, "অন্য অ্যাপের উপরে দেখানো",
                "বাটনটা স্ক্রিনে ভাসিয়ে রাখার জন্য (জরুরি)",
                Settings.canDrawOverlays(this),
                () -> open(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()))));

        permRow(perms, "Accessibility",
                "Back, Home, Recent, স্ক্রিনশট, লক, পাওয়ার মেনু আর নির্দিষ্ট অ্যাপে লুকানোর জন্য। "
                        + "Accessibility-তে \"FloatTouch\" খুঁজে চালু করুন।",
                TouchAccessibilityService.isEnabled(this),
                () -> open(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));

        if (!TouchAccessibilityService.isEnabled(this)) {
            TextView note = UI.text(this,
                    "⚠️ চালু করতে না দিলে (\"Restricted setting\" দেখালে): নিচের বোতাম থেকে App info খুলুন → "
                            + "উপরের ডান কোণের ⋮ → \"Allow restricted settings\" চাপুন → তারপর আবার Accessibility চালু করুন।",
                    12.5f, 0xFFB26A00, false);
            perms.addView(note, UI.margins(this, 6));
            Button info = UI.button(this, "App info খুলুন", 0xFF607D8B);
            info.setOnClickListener(v -> open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName()))));
            perms.addView(info, UI.margins(this, 8));
        }

        permRow(perms, "সিস্টেম সেটিংস বদলানো",
                "আলো কমানো-বাড়ানো আর অটো-রোটেটের জন্য",
                Settings.System.canWrite(this),
                () -> open(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                        Uri.parse("package:" + getPackageName()))));

        NotificationManager nm = getSystemService(NotificationManager.class);
        permRow(perms, "Do Not Disturb",
                "পুরো সাইলেন্ট মোডের জন্য (না দিলে শুধু ভাইব্রেট হবে)",
                nm.isNotificationPolicyAccessGranted(),
                () -> open(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)));

        if (Build.VERSION.SDK_INT >= 33) {
            boolean granted = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
            permRow(perms, "নোটিফিকেশন",
                    "নোটিফিকেশন থেকে বাটন লুকানো/দেখানো ও বন্ধ করার জন্য",
                    granted,
                    () -> requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 7));
        }
        root.addView(perms, UI.margins(this, 14));

        root.addView(UI.footer(this, "Created by Arafat"));
    }

    private void permRow(LinearLayout parent, String title, String desc, boolean ok, Runnable fix) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, UI.dp(this, 14), 0, 0);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(UI.text(this, (ok ? "✅ " : "❌ ") + title, 15.5f, 0xFF1B2330, true));
        texts.addView(UI.text(this, desc, 12.5f, 0xFF7A8290, false));
        row.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        if (!ok) {
            Button b = UI.button(this, "দিন", UI.ACCENT);
            b.setTextSize(13);
            b.setMinWidth(0);
            b.setMinimumWidth(0);
            b.setPadding(UI.dp(this, 18), UI.dp(this, 8), UI.dp(this, 18), UI.dp(this, 8));
            b.setOnClickListener(v -> fix.run());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = UI.dp(this, 10);
            row.addView(b, lp);
        }
        parent.addView(row);
    }

    private void toggleService() {
        if (FloatingService.isRunning()) {
            startService(new Intent(this, FloatingService.class).setAction(FloatingService.ACTION_STOP));
        } else {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "আগে \"অন্য অ্যাপের উপরে দেখানো\" অনুমতি দিন", Toast.LENGTH_LONG).show();
                open(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
                return;
            }
            Prefs.putBool(this, Prefs.ENABLED, true);
            startForegroundService(new Intent(this, FloatingService.class));
        }
        new Handler(Looper.getMainLooper()).postDelayed(this::build, 400);
    }

    private void open(Intent i) {
        try {
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "সেটিংস খোলা যায়নি", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        build();
    }
}
