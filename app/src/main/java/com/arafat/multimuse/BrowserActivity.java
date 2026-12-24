package com.arafat.multimuse;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.webkit.Profile;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

/** Shows one account in its own isolated browser profile. */
public class BrowserActivity extends LockedActivity {
    private static final int REQ_FILE = 1;
    private WebView web;
    private Profile profile;
    private ValueCallback<Uri[]> fileCallback;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        // Without isolation all accounts would share one login, so stop instead.
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            toast("Play Store থেকে Android System WebView ও Chrome update করুন");
            finish();
            return;
        }
        String name = getIntent().getStringExtra("name");

        web = new WebView(this);
        WebViewCompat.setProfile(web, getIntent().getStringExtra("profile")); // must come first
        profile = WebViewCompat.getProfile(web);
        profile.getCookieManager().setAcceptCookie(true);
        profile.getCookieManager().setAcceptThirdPartyCookies(web, true);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xFF1F4E5F);
        bar.setPadding(dp(4), dp(2), dp(4), dp(2));
        Button list = new Button(this);
        list.setText("☰ তালিকা");
        list.setOnClickListener(v -> finish());
        bar.addView(list);
        // Shows the real site, so the person can check it before typing a password.
        TextView label = new TextView(this);
        label.setTextColor(Color.WHITE);
        label.setMaxLines(2);
        label.setPadding(dp(10), 0, dp(10), 0);
        label.setText(name);
        bar.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button reload = new Button(this);
        reload.setText("↻");
        reload.setOnClickListener(v -> web.reload());
        bar.addView(reload, new LinearLayout.LayoutParams(dp(52), ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(bar);
        root.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String scheme = r.getUrl().getScheme();
                // Links to other apps are blocked: they would open under that app's own login.
                return !("https".equals(scheme) || "http".equals(scheme));
            }
            @Override public void doUpdateVisitedHistory(WebView v, String url, boolean isReload) {
                String host = Uri.parse(url).getHost();
                label.setText(host == null ? name : name + "\n" + host);
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                try {
                    App.skipNextLock = true;
                    startActivityForResult(p.createIntent(), REQ_FILE);
                } catch (ActivityNotFoundException e) {
                    App.skipNextLock = false;
                    fileCallback = null;
                    toast("ফাইল বাছার app পাওয়া যায়নি");
                    return false;
                }
                return true;
            }
        });
        setContentView(root);
        web.loadUrl(getIntent().getStringExtra("url"));
    }

    @Override protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (req != REQ_FILE) return;
        App.skipNextLock = false;
        if (fileCallback == null) return;
        fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data));
        fileCallback = null;
    }

    @Override public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override protected void onPause() {
        super.onPause();
        if (profile != null) profile.getCookieManager().flush(); // write the login to disk
    }

    @Override protected void onDestroy() {
        if (web != null) {
            ((ViewGroup) web.getParent()).removeView(web);
            web.destroy(); // only one account runs at a time
        }
        super.onDestroy();
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
}
