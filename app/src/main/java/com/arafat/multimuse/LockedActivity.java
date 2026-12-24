package com.arafat.multimuse;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Intent;
import android.view.View;

/** Asks for the phone's own PIN, pattern or fingerprint before showing anything. */
public abstract class LockedActivity extends Activity {
    private static final int REQ_LOCK = 99;
    private boolean asking = false;

    @Override protected void onResume() {
        super.onResume();
        KeyguardManager km = getSystemService(KeyguardManager.class);
        if (App.unlocked || !km.isDeviceSecure()) { showContent(true); return; }
        showContent(false);
        if (asking) return;
        Intent i = km.createConfirmDeviceCredentialIntent("Multi Muse", "অ্যাপ খুলতে ফোনের লক দিন");
        if (i == null) { showContent(true); return; }
        asking = true;
        startActivityForResult(i, REQ_LOCK);
    }

    @Override protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (req != REQ_LOCK) return;
        asking = false;
        if (result == RESULT_OK) App.unlocked = true;
        else finishAffinity();
    }

    private void showContent(boolean show) {
        findViewById(android.R.id.content).setVisibility(show ? View.VISIBLE : View.INVISIBLE);
    }

    int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
