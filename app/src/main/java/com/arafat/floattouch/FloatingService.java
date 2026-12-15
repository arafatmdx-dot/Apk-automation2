package com.arafat.floattouch;

import android.accessibilityservice.AccessibilityService;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.graphics.drawable.RippleDrawable;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class FloatingService extends Service {
    public static FloatingService instance;

    public static final String ACTION_TOGGLE = "com.arafat.floattouch.TOGGLE";
    public static final String ACTION_STOP = "com.arafat.floattouch.STOP";
    public static final String ACTION_RELOAD = "com.arafat.floattouch.RELOAD";
    private static final String CHANNEL = "floattouch_channel";

    private WindowManager wm;
    private BubbleView bubble;
    private WindowManager.LayoutParams bp;
    private FrameLayout menuRoot;
    private boolean menuShowing, hiddenByUser, hiddenByApp, tempHidden;
    private int sizePx;
    private final Handler h = new Handler(Looper.getMainLooper());
    private Toast toast;

    private CameraManager cam;
    private String torchId;
    private boolean torchOn;
    private CameraManager.TorchCallback torchCb;

    private final Runnable fadeRunnable = new Runnable() {
        @Override
        public void run() {
            if (bubble != null && !menuShowing) {
                bubble.animate().alpha(Prefs.getInt(FloatingService.this, Prefs.IDLE, Prefs.DEF_IDLE) / 100f)
                        .setDuration(400).start();
            }
        }
    };

    public static boolean isRunning() {
        return instance != null;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        startFg();
        if (!Settings.canDrawOverlays(this)) {
            stopSelf();
            return;
        }
        createBubble();
        setupTorch();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent != null ? intent.getAction() : null;
        if (ACTION_STOP.equals(a)) {
            Prefs.putBool(this, Prefs.ENABLED, false);
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_TOGGLE.equals(a)) {
            hiddenByUser = !hiddenByUser;
            if (hiddenByUser) closeMenu();
            updateVisibility();
            startFg();
        } else if (ACTION_RELOAD.equals(a)) {
            applyPrefs();
        }
        return START_STICKY;
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        h.postDelayed(() -> {
            if (bubble != null) clampAndSnap(false);
        }, 300);
    }

    @Override
    public void onDestroy() {
        h.removeCallbacksAndMessages(null);
        closeMenu();
        if (bubble != null) {
            try { wm.removeView(bubble); } catch (Exception ignored) { }
            bubble = null;
        }
        if (cam != null && torchCb != null) {
            try { cam.unregisterTorchCallback(torchCb); } catch (Exception ignored) { }
        }
        instance = null;
        super.onDestroy();
    }

    // ---------------------------------------------------------------- notification

    private void startFg() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "ফ্লোটিং বাটন",
                    NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        int fl = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), fl);
        PendingIntent toggle = PendingIntent.getService(this, 1,
                new Intent(this, FloatingService.class).setAction(ACTION_TOGGLE), fl);
        PendingIntent stop = PendingIntent.getService(this, 2,
                new Intent(this, FloatingService.class).setAction(ACTION_STOP), fl);
        Icon ic = Icon.createWithResource(this, R.drawable.ic_stat);

        Notification n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("FloatTouch চালু আছে")
                .setContentText(hiddenByUser ? "বাটন এখন লুকানো" : "বাটন স্ক্রিনে দেখা যাচ্ছে")
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(ic, hiddenByUser ? "দেখান" : "লুকান", toggle).build())
                .addAction(new Notification.Action.Builder(ic, "বন্ধ করুন", stop).build())
                .build();

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, n);
        }
    }

    // ---------------------------------------------------------------- bubble

    private int dp(float v) {
        return UI.dp(this, v);
    }

    private Point screen() {
        if (Build.VERSION.SDK_INT >= 30) {
            Rect r = wm.getCurrentWindowMetrics().getBounds();
            return new Point(r.width(), r.height());
        }
        Point p = new Point();
        wm.getDefaultDisplay().getRealSize(p);
        return p;
    }

    private void createBubble() {
        bubble = new BubbleView(this);
        sizePx = dp(Prefs.getInt(this, Prefs.SIZE, Prefs.DEF_SIZE));
        bp = new WindowManager.LayoutParams(sizePx, sizePx,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        bp.gravity = Gravity.TOP | Gravity.START;
        Point s = screen();
        int x = Prefs.getInt(this, Prefs.X, -1);
        bp.x = x < 0 ? s.x - sizePx : x;
        bp.y = Prefs.getInt(this, Prefs.Y, s.y / 3);
        bubble.set(Prefs.getInt(this, Prefs.COLOR, Prefs.DEF_COLOR), Prefs.getInt(this, Prefs.STYLE, 0));
        bubble.setOnTouchListener(new BubbleTouch());
        wm.addView(bubble, bp);
        clampAndSnap(false);
        wake();
    }

    private void applyPrefs() {
        if (bubble == null) return;
        sizePx = dp(Prefs.getInt(this, Prefs.SIZE, Prefs.DEF_SIZE));
        bp.width = sizePx;
        bp.height = sizePx;
        bubble.set(Prefs.getInt(this, Prefs.COLOR, Prefs.DEF_COLOR), Prefs.getInt(this, Prefs.STYLE, 0));
        clampAndSnap(false);
        hiddenByApp = false;
        updateVisibility();
        wake();
    }

    private void safeUpdate() {
        try {
            if (bubble != null && bubble.isAttachedToWindow()) wm.updateViewLayout(bubble, bp);
        } catch (Exception ignored) { }
    }

    private void savePos() {
        Prefs.putInt(this, Prefs.X, bp.x);
        Prefs.putInt(this, Prefs.Y, bp.y);
    }

    private void clampAndSnap(boolean animate) {
        Point s = screen();
        int targetX = (bp.x + sizePx / 2 < s.x / 2) ? 0 : s.x - sizePx;
        bp.y = Math.max(dp(24), Math.min(bp.y, s.y - sizePx - dp(48)));
        if (!animate) {
            bp.x = targetX;
            safeUpdate();
            savePos();
            return;
        }
        ValueAnimator va = ValueAnimator.ofInt(bp.x, targetX);
        va.setDuration(220);
        va.setInterpolator(new DecelerateInterpolator());
        va.addUpdateListener(an -> {
            bp.x = (int) an.getAnimatedValue();
            safeUpdate();
        });
        va.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                savePos();
            }
        });
        va.start();
    }

    private void wake() {
        if (bubble == null) return;
        h.removeCallbacks(fadeRunnable);
        bubble.animate().cancel();
        bubble.setAlpha(Prefs.getInt(this, Prefs.OPACITY, Prefs.DEF_OPACITY) / 100f);
        h.postDelayed(fadeRunnable, Prefs.getInt(this, Prefs.DELAY, Prefs.DEF_DELAY) * 1000L);
    }

    private void updateVisibility() {
        if (bubble == null) return;
        boolean hide = hiddenByUser || hiddenByApp || menuShowing || tempHidden;
        bubble.setVisibility(hide ? View.GONE : View.VISIBLE);
        if (!hide) wake();
    }

    /** Called by the accessibility service whenever another app comes to the front. */
    public void onForegroundApp(String pkg) {
        if (pkg.equals(getPackageName()) || pkg.equals("com.android.systemui")) return;
        String ime = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        if (ime != null && ime.startsWith(pkg + "/")) return;
        boolean hide = Prefs.getList(this, Prefs.HIDE, "").contains(pkg);
        if (hide != hiddenByApp) {
            hiddenByApp = hide;
            if (hide) closeMenu();
            updateVisibility();
        }
    }

    private class BubbleTouch implements View.OnTouchListener {
        float downX, downY;
        int startX, startY;
        boolean dragging;
        final int slop = ViewConfiguration.get(FloatingService.this).getScaledTouchSlop();

        final GestureDetector gd = new GestureDetector(FloatingService.this,
                new GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public boolean onDown(MotionEvent e) { return true; }

                    @Override
                    public boolean onSingleTapUp(MotionEvent e) {
                        if ("NONE".equals(Prefs.action(FloatingService.this, Prefs.DOUBLE))) {
                            runAction(Prefs.action(FloatingService.this, Prefs.TAP));
                        }
                        return true;
                    }

                    @Override
                    public boolean onSingleTapConfirmed(MotionEvent e) {
                        if (!"NONE".equals(Prefs.action(FloatingService.this, Prefs.DOUBLE))) {
                            runAction(Prefs.action(FloatingService.this, Prefs.TAP));
                        }
                        return true;
                    }

                    @Override
                    public boolean onDoubleTap(MotionEvent e) {
                        String d = Prefs.action(FloatingService.this, Prefs.DOUBLE);
                        runAction("NONE".equals(d) ? Prefs.action(FloatingService.this, Prefs.TAP) : d);
                        return true;
                    }

                    @Override
                    public void onLongPress(MotionEvent e) {
                        if (dragging || bubble == null) return;
                        bubble.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                        runAction(Prefs.action(FloatingService.this, Prefs.LONG));
                    }
                });

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            wake();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getRawX();
                    downY = e.getRawY();
                    startX = bp.x;
                    startY = bp.y;
                    dragging = false;
                    break;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                    if (!dragging && (Math.abs(dx) > slop || Math.abs(dy) > slop)) {
                        dragging = true;
                        MotionEvent c = MotionEvent.obtain(e);
                        c.setAction(MotionEvent.ACTION_CANCEL);
                        gd.onTouchEvent(c);
                        c.recycle();
                    }
                    if (dragging) {
                        bp.x = startX + (int) dx;
                        bp.y = startY + (int) dy;
                        safeUpdate();
                    }
                    break;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (dragging) {
                        clampAndSnap(true);
                        return true;
                    }
                    break;
            }
            if (!dragging) gd.onTouchEvent(e);
            return true;
        }
    }

    // ---------------------------------------------------------------- menu

    private void showMenu() {
        if (menuShowing) return;
        menuShowing = true;
        updateVisibility();
        menuRoot = new FrameLayout(this);
        menuRoot.setBackgroundColor(0x66000000);
        menuRoot.setOnClickListener(v -> closeMenu());
        WindowManager.LayoutParams mp = new WindowManager.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        try {
            wm.addView(menuRoot, mp);
        } catch (Exception e) {
            menuShowing = false;
            menuRoot = null;
            updateVisibility();
            return;
        }
        buildPanel(mainCells());
    }

    private void closeMenu() {
        if (!menuShowing) return;
        menuShowing = false;
        if (menuRoot != null) {
            try { wm.removeView(menuRoot); } catch (Exception ignored) { }
        }
        menuRoot = null;
        updateVisibility();
    }

    private List<View> mainCells() {
        List<View> cells = new ArrayList<>();
        for (String id : Prefs.getList(this, Prefs.MENU, Prefs.DEF_MENU)) {
            cells.add(cell(Actions.icon(id), null, Actions.label(id), v -> runAction(id)));
        }
        return cells;
    }

    private void showApps() {
        PackageManager pm = getPackageManager();
        List<View> cells = new ArrayList<>();
        cells.add(cell("⬅️", null, "ফিরে যান", v -> buildPanel(mainCells())));
        for (String pkg : Prefs.getList(this, Prefs.FAV, "")) {
            try {
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                Drawable icon = pm.getApplicationIcon(ai);
                String name = pm.getApplicationLabel(ai).toString();
                cells.add(cell(null, icon, name, v -> {
                    closeMenu();
                    Intent li = pm.getLaunchIntentForPackage(pkg);
                    if (li != null) open(li);
                }));
            } catch (Exception ignored) { }
        }
        if (cells.size() == 1) {
            cells.add(cell("➕", null, "অ্যাপ যোগ করুন", v -> {
                closeMenu();
                open(new Intent(this, SettingsActivity.class));
            }));
        }
        buildPanel(cells);
    }

    private void buildPanel(List<View> cells) {
        if (menuRoot == null) return;
        menuRoot.removeAllViews();
        GridLayout g = new GridLayout(this);
        g.setColumnCount(3);
        int pad = dp(12);
        g.setPadding(pad, pad, pad, pad);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF0222222);
        bg.setCornerRadius(dp(26));
        g.setBackground(bg);
        g.setClickable(true); // taps on the card itself must not close the menu
        for (View c : cells) g.addView(c);
        menuRoot.addView(g, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        g.setScaleX(0.85f);
        g.setScaleY(0.85f);
        g.setAlpha(0f);
        g.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(160).start();
    }

    private View cell(String emoji, Drawable icon, String label, View.OnClickListener cl) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = dp(86);
        lp.height = dp(86);
        l.setLayoutParams(lp);

        GradientDrawable mask = new GradientDrawable();
        mask.setColor(0xFFFFFFFF);
        mask.setCornerRadius(dp(18));
        l.setBackground(new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), null, mask));

        if (icon != null) {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(icon);
            l.addView(iv, new LinearLayout.LayoutParams(dp(38), dp(38)));
        } else {
            TextView t = new TextView(this);
            t.setText(emoji);
            t.setTextSize(26);
            t.setGravity(Gravity.CENTER);
            l.addView(t);
        }
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(0xFFFFFFFF);
        tv.setTextSize(11);
        tv.setGravity(Gravity.CENTER);
        tv.setMaxLines(1);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setPadding(dp(4), dp(4), dp(4), 0);
        l.addView(tv);
        l.setOnClickListener(cl);
        return l;
    }

    // ---------------------------------------------------------------- actions

    void runAction(String id) {
        switch (id) {
            case "NONE": return;
            case "MENU": showMenu(); return;
            case "APPS":
                if (!menuShowing) showMenu();
                showApps();
                return;
            case "VOL_UP": volume(true); return;
            case "VOL_DOWN": volume(false); return;
            case "BRIGHT_UP": brightness(true); return;
            case "BRIGHT_DOWN": brightness(false); return;
        }
        closeMenu();
        switch (id) {
            case "BACK": global(AccessibilityService.GLOBAL_ACTION_BACK); break;
            case "HOME": global(AccessibilityService.GLOBAL_ACTION_HOME); break;
            case "RECENTS": global(AccessibilityService.GLOBAL_ACTION_RECENTS); break;
            case "NOTIFICATIONS": global(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS); break;
            case "QUICK_SETTINGS": global(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS); break;
            case "LOCK": global(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN); break;
            case "POWER": global(AccessibilityService.GLOBAL_ACTION_POWER_DIALOG); break;
            case "SCREENSHOT": screenshot(); break;
            case "SILENT": silent(); break;
            case "FLASHLIGHT": torch(); break;
            case "ROTATION": rotation(); break;
            case "WIFI":
                open(Build.VERSION.SDK_INT >= 29
                        ? new Intent(Settings.Panel.ACTION_WIFI)
                        : new Intent(Settings.ACTION_WIFI_SETTINGS));
                break;
            case "BLUETOOTH": open(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); break;
            case "SETTINGS": open(new Intent(this, SettingsActivity.class)); break;
        }
    }

    private void toast(String s) {
        if (toast != null) toast.cancel();
        toast = Toast.makeText(this, s, Toast.LENGTH_SHORT);
        toast.show();
    }

    private void open(Intent i) {
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            toast("খোলা যায়নি");
        }
    }

    private void global(int action) {
        if (!TouchAccessibilityService.doGlobal(action)) needAccessibility();
    }

    private void needAccessibility() {
        toast("আগে Accessibility অনুমতি চালু করুন");
        open(new Intent(this, MainActivity.class));
    }

    private void screenshot() {
        if (TouchAccessibilityService.instance == null) {
            needAccessibility();
            return;
        }
        tempHidden = true;
        updateVisibility();
        h.postDelayed(() -> {
            global(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT);
            h.postDelayed(() -> {
                tempHidden = false;
                updateVisibility();
            }, 1500);
        }, 400);
    }

    private void volume(boolean up) {
        AudioManager am = getSystemService(AudioManager.class);
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                up ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER,
                AudioManager.FLAG_SHOW_UI);
    }

    private void silent() {
        AudioManager am = getSystemService(AudioManager.class);
        NotificationManager nm = getSystemService(NotificationManager.class);
        int m = am.getRingerMode();
        try {
            if (m == AudioManager.RINGER_MODE_NORMAL) {
                am.setRingerMode(AudioManager.RINGER_MODE_VIBRATE);
                toast("📳 ভাইব্রেট মোড");
            } else if (m == AudioManager.RINGER_MODE_VIBRATE && nm.isNotificationPolicyAccessGranted()) {
                am.setRingerMode(AudioManager.RINGER_MODE_SILENT);
                toast("🔕 সাইলেন্ট মোড");
            } else {
                am.setRingerMode(AudioManager.RINGER_MODE_NORMAL);
                toast("🔔 সাউন্ড চালু");
            }
        } catch (SecurityException e) {
            toast("সাইলেন্ট মোডের অনুমতি দিন");
            open(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
        }
    }

    private void setupTorch() {
        cam = getSystemService(CameraManager.class);
        if (cam == null) return;
        try {
            for (String id : cam.getCameraIdList()) {
                CameraCharacteristics cc = cam.getCameraCharacteristics(id);
                Boolean flash = cc.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                Integer facing = cc.get(CameraCharacteristics.LENS_FACING);
                if (Boolean.TRUE.equals(flash) && facing != null
                        && facing == CameraCharacteristics.LENS_FACING_BACK) {
                    torchId = id;
                    break;
                }
            }
        } catch (Exception ignored) { }
        torchCb = new CameraManager.TorchCallback() {
            @Override
            public void onTorchModeChanged(String cameraId, boolean enabled) {
                if (cameraId.equals(torchId)) torchOn = enabled;
            }
        };
        try { cam.registerTorchCallback(torchCb, h); } catch (Exception ignored) { }
    }

    private void torch() {
        if (cam == null || torchId == null) {
            toast("এই ফোনে টর্চ পাওয়া যায়নি");
            return;
        }
        try {
            cam.setTorchMode(torchId, !torchOn);
        } catch (Exception e) {
            toast("টর্চ চালু করা যায়নি (ক্যামেরা ব্যস্ত)");
        }
    }

    private boolean canWrite() {
        if (Settings.System.canWrite(this)) return true;
        closeMenu();
        toast("সিস্টেম সেটিংস বদলানোর অনুমতি দিন");
        open(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + getPackageName())));
        return false;
    }

    private void rotation() {
        if (!canWrite()) return;
        ContentResolver cr = getContentResolver();
        int on = Settings.System.getInt(cr, Settings.System.ACCELEROMETER_ROTATION, 0);
        Settings.System.putInt(cr, Settings.System.ACCELEROMETER_ROTATION, on == 1 ? 0 : 1);
        toast(on == 1 ? "🔒 রোটেশন লক" : "🔄 অটো-রোটেট চালু");
    }

    private void brightness(boolean up) {
        if (!canWrite()) return;
        ContentResolver cr = getContentResolver();
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
        int b = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128);
        b = Math.max(5, Math.min(255, b + (up ? 25 : -25)));
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, b);
        toast("আলো " + (b * 100 / 255) + "%");
    }
}
