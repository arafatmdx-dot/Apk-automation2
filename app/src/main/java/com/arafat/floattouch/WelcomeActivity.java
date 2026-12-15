package com.arafat.floattouch;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class WelcomeActivity extends Activity {
    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean gone;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFF0F1B2D);
        getWindow().setNavigationBarColor(0xFF1E3A5F);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        int p = UI.dp(this, 32);
        root.setPadding(p, p, p, p);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF0F1B2D, 0xFF1E3A5F}));

        BubbleView logo = new BubbleView(this);
        logo.set(0xFF3A4A5E, 0);
        root.addView(logo, new LinearLayout.LayoutParams(UI.dp(this, 96), UI.dp(this, 96)));

        TextView hi = UI.text(this, "স্বাগতম! 👋", 30, 0xFFFFFFFF, true);
        hi.setGravity(Gravity.CENTER);
        root.addView(hi, UI.margins(this, 28));

        TextView name = UI.text(this, "FloatTouch", 20, 0xFFB8C7DB, false);
        name.setGravity(Gravity.CENTER);
        root.addView(name, UI.margins(this, 6));

        TextView by = UI.text(this, "Created by Arafat", 17, 0xFFFFD54F, true);
        by.setGravity(Gravity.CENTER);
        root.addView(by, UI.margins(this, 22));

        Button go = UI.button(this, "শুরু করুন", UI.ACCENT);
        go.setOnClickListener(v -> next());
        LinearLayout.LayoutParams lp = UI.margins(this, 48);
        lp.width = UI.dp(this, 220);
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(go, lp);

        setContentView(root);

        root.setAlpha(0f);
        root.animate().alpha(1f).setDuration(500).start();
        h.postDelayed(this::next, 3000);
    }

    private void next() {
        if (gone) return;
        gone = true;
        startActivity(new Intent(this, MainActivity.class));
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }

    @Override
    protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
