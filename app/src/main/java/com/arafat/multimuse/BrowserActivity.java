package com.arafat.multimuse;

import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.Toast;
import androidx.webkit.Profile;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;
import java.security.GeneralSecurityException;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** A browser window for one tab, running in that tab's own isolated profile. */
public class BrowserActivity extends BaseActivity {
    private static final int REQ_FILE = 1;
    /** Finds the login boxes on a page. Shared by saving and filling. */
    private static final String FIND_FIELDS =
        "function vis(q){return Array.from(document.querySelectorAll(q))"
        + ".filter(function(e){return e.offsetParent!==null&&!e.disabled;})[0];}"
        + "var P=vis('input[type=password]');"
        + "var U=vis('input[type=email],input[autocomplete~=username],input[name=email],input[name=username]')"
        + "||(P?vis('input[type=text],input[type=tel]'):null);";

    private Store store;
    private Vault vault;
    private String id;
    private WebView web;
    private Profile profile;
    private EditText address;
    private ProgressBar progress;
    private FrameLayout frame;
    private View fullscreen;
    private WebChromeClient.CustomViewCallback fullscreenCallback;
    private ValueCallback<Uri[]> fileCallback;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        // Without isolation all tabs would share one login, so stop instead.
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            toast("Play Store থেকে Android System WebView ও Chrome update করুন");
            finish();
            return;
        }
        store = new Store(this);
        vault = new Vault(this);
        id = getIntent().getStringExtra("id");
        Account tab = store.find(store.load(), id);
        if (tab == null) { finish(); return; }

        web = new WebView(this);
        WebViewCompat.setProfile(web, tab.profile()); // must come before any other use
        profile = WebViewCompat.getProfile(web);
        profile.getCookieManager().setAcceptCookie(true);
        profile.getCookieManager().setAcceptThirdPartyCookies(web, true);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);

        if (tab.pc && !PcMode.apply(this, web)) {
            toast("PC mode পুরো কাজ করতে Play Store থেকে Android System WebView update করুন");
        }

        buildScreen();
        connectPage();
        web.loadUrl(tab.url);
    }

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xFF1F4E5F);
        bar.setPadding(dp(4), dp(4), dp(4), dp(4));

        bar.addView(barButton("☰", "ট্যাবের তালিকা", v -> finish()));
        address = new EditText(this);
        address.setSingleLine(true);
        address.setTextSize(15);
        address.setTextColor(0xFF222222);
        address.setBackgroundColor(Color.WHITE);
        address.setPadding(dp(10), dp(9), dp(10), dp(9));
        address.setHint("ঠিকানা বা search লিখুন");
        address.setSelectAllOnFocus(true);
        address.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        address.setOnEditorActionListener((v, action, e) -> { go(); return true; });
        address.setOnFocusChangeListener((v, focused) -> { if (!focused) showAddress(web.getUrl()); });
        bar.addView(address, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        bar.addView(barButton("＋", "নতুন ট্যাব", v -> {
            startActivity(new Intent(this, BrowserActivity.class).putExtra("id", store.newTab()));
            finish();
        }));
        bar.addView(barButton("⋮", "মেনু", this::showMenu));
        root.addView(bar);

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        root.addView(progress, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));
        root.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        frame = new FrameLayout(this);
        frame.addView(root);
        setContentView(frame);
    }

    private Button barButton(String text, String description, View.OnClickListener l) {
        Button b = new Button(this, null, android.R.attr.borderlessButtonStyle);
        b.setText(text);
        b.setTextSize(20);
        b.setTextColor(Color.WHITE);
        b.setContentDescription(description);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(0, 0, 0, 0);
        b.setOnClickListener(l);
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(46), dp(46)));
        return b;
    }

    private void connectPage() {
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String scheme = r.getUrl().getScheme();
                if ("https".equals(scheme) || "http".equals(scheme)) return false;
                boolean contact = "tel".equals(scheme) || "mailto".equals(scheme) || "sms".equals(scheme);
                if (contact && r.hasGesture()) {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl())); }
                    catch (ActivityNotFoundException e) { toast("এই link খোলার app নেই"); }
                }
                // Links into other apps are blocked: they would open under that app's own login.
                return true;
            }
            @Override public void doUpdateVisitedHistory(WebView v, String url, boolean isReload) {
                if (!address.hasFocus()) showAddress(url);
            }
            @Override public void onPageFinished(WebView v, String url) { remember(); }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) {
                progress.setProgress(p);
                progress.setVisibility(p < 100 ? View.VISIBLE : View.INVISIBLE);
            }
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                try {
                    startActivityForResult(p.createIntent(), REQ_FILE);
                } catch (ActivityNotFoundException e) {
                    fileCallback = null;
                    toast("ফাইল বাছার app পাওয়া যায়নি");
                    return false;
                }
                return true;
            }
            @Override public void onShowCustomView(View view, CustomViewCallback cb) {
                if (fullscreen != null) { cb.onCustomViewHidden(); return; }
                fullscreen = view;
                fullscreenCallback = cb;
                view.setBackgroundColor(Color.BLACK);
                frame.addView(view, new FrameLayout.LayoutParams(-1, -1));
                getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            }
            @Override public void onHideCustomView() {
                if (fullscreen == null) return;
                frame.removeView(fullscreen);
                fullscreen = null;
                getWindow().getDecorView().setSystemUiVisibility(0);
                fullscreenCallback.onCustomViewHidden();
            }
        });
        web.setDownloadListener((url, agent, disposition, mime, size) -> download(url, agent, disposition, mime));
    }

    // ---- moving around

    private void go() {
        String url = toUrl(address.getText().toString());
        if (url == null) return;
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(address.getWindowToken(), 0);
        web.requestFocus();
        showAddress(url);
        web.loadUrl(url);
    }

    /** Turns typed text into a web address, or into a Google search. */
    static String toUrl(String typed) {
        String t = typed.trim();
        if (t.isEmpty()) return null;
        String low = t.toLowerCase(java.util.Locale.ROOT);
        if (low.startsWith("https://") || low.startsWith("http://")) return t;
        if (t.matches("[^\\s/:@]+\\.[^\\s/:@.]{2,}(:\\d+)?([/?#]\\S*)?")) return "https://" + t;
        return "https://www.google.com/search?q=" + Uri.encode(t);
    }

    private void showAddress(String url) {
        address.setText(url == null ? "" : url);
        address.setSelection(0); // keep the site name in view, not the end of a long link
    }

    /** Saves where this tab is, so that it opens on the same page next time. */
    private void remember() {
        String url = web.getUrl();
        if (url == null || !(url.startsWith("https://") || url.startsWith("http://"))) return;
        List<Account> all = store.load();
        Account tab = store.find(all, id);
        if (tab == null) return;
        tab.url = url;
        String title = web.getTitle();
        if (!tab.named && title != null && !title.trim().isEmpty()) tab.name = title.trim();
        store.save(all);
    }

    private void showMenu(View anchor) {
        Account tab = store.find(store.load(), id);
        if (tab == null) return;
        PopupMenu m = new PopupMenu(this, anchor);
        m.getMenu().add(0, 6, 0, tab.pc ? "💻 PC mode চালু (বন্ধ করুন)" : "📱 Mobile mode (PC mode চালু করুন)");
        String[] items = {"🔑 Password বসান", "💾 Password সেভ করুন", "ট্যাবের নাম দিন",
            "↻ Reload", "→ সামনের পাতা", "Link share করুন"};
        for (int i = 0; i < items.length; i++) m.getMenu().add(0, i, i + 1, items[i]);
        m.getMenu().findItem(4).setEnabled(web.canGoForward());
        m.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 0: fillLogin(); break;
                case 1: readLogin(); break;
                case 2: rename(); break;
                case 3: web.reload(); break;
                case 4: web.goForward(); break;
                case 6: switchMode(); break;
                default:
                    if (web.getUrl() != null) startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND)
                        .setType("text/plain").putExtra(Intent.EXTRA_TEXT, web.getUrl()), null));
            }
            return true;
        });
        m.show();
    }

    /** Turns PC mode on or off for this tab, then opens the same page again in the new mode. */
    private void switchMode() {
        List<Account> all = store.load();
        Account tab = store.find(all, id);
        if (tab == null) return;
        new AlertDialog.Builder(this)
            .setTitle(tab.pc ? "Mobile mode-এ যাবেন?" : "PC mode-এ যাবেন?")
            .setMessage("পাতাটা আবার খুলবে। Site এটাকে নতুন device ভেবে আবার login বা OTP চাইতে পারে।")
            .setNegativeButton("না", null)
            .setPositiveButton("হ্যাঁ", (d, w) -> {
                tab.pc = !tab.pc;
                store.save(all);
                recreate();
            }).show();
    }

    private void rename() {
        List<Account> all = store.load();
        Account tab = store.find(all, id);
        if (tab == null) return;
        EditText name = new EditText(this);
        name.setSingleLine(true);
        name.setText(tab.name);
        new AlertDialog.Builder(this).setTitle("ট্যাবের নাম").setView(name)
            .setNegativeButton("বাতিল", null)
            .setPositiveButton("সেভ", (d, w) -> {
                String n = name.getText().toString().trim();
                if (n.isEmpty()) return;
                tab.name = n;
                tab.named = true;
                store.save(all);
            }).show();
    }

    // ---- saved passwords: one per site in each tab, never shared between tabs

    /** The site a password may be used on, or null when the page is not secure. */
    private String secureHost() {
        String url = web.getUrl();
        Uri u = Uri.parse(url == null ? "" : url);
        if (u.getHost() == null || !"https".equals(u.getScheme())) {
            toast("নিরাপদ (https) site ছাড়া password ব্যবহার হবে না");
            return null;
        }
        return u.getHost();
    }

    private static String key(String host) {
        return host.startsWith("www.") ? host.substring(4) : host.startsWith("m.") ? host.substring(2) : host;
    }

    /** Reads what is typed in the login form, then lets the person check it before saving. */
    private void readLogin() {
        String host = secureHost();
        if (host == null) return;
        web.evaluateJavascript("(function(){" + FIND_FIELDS + "return [U?U.value:'',P?P.value:''];})()", r -> {
            String u = "", p = "";
            try {
                JSONArray a = new JSONArray(r);
                u = a.getString(0);
                p = a.getString(1);
            } catch (JSONException e) { /* nothing readable on this page: the person types it */ }
            askSave(host, u, p);
        });
    }

    private void askSave(String host, String u, String p) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        EditText user = new EditText(this);
        user.setHint("Email বা username");
        user.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        user.setText(u);
        EditText pass = new EditText(this);
        pass.setHint("Password");
        pass.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        pass.setText(p);
        box.addView(user);
        box.addView(pass);
        new AlertDialog.Builder(this).setTitle(key(host)).setMessage("শুধু এই ট্যাবের জন্য সেভ হবে").setView(box)
            .setNegativeButton("বাতিল", null)
            .setPositiveButton("সেভ", (d, w) -> {
                if (pass.length() == 0) { toast("Password খালি, সেভ হয়নি"); return; }
                try {
                    vault.put(id + "|" + key(host), user.getText().toString().trim(), pass.getText().toString());
                    toast("সেভ হয়েছে");
                } catch (GeneralSecurityException e) {
                    toast("সেভ হয়নি, আবার চেষ্টা করুন");
                }
            }).show();
    }

    /** Types the saved email and password into the form. The person presses Log in. */
    private void fillLogin() {
        String host = secureHost();
        if (host == null) return;
        String[] login;
        try {
            login = vault.get(id + "|" + key(host));
            if (login == null && fromOldVersion(host)) login = vault.get(id);
        } catch (GeneralSecurityException e) {
            toast("সেভ করা password পড়া যায়নি, আবার সেভ করুন");
            return;
        }
        if (login == null) { toast("এই ট্যাবে " + key(host) + "-এর password সেভ নেই"); return; }
        // The host is checked again inside the page, in case it moved on in the meantime.
        String js = "(function(h,u,p){if(location.hostname!==h||location.protocol!=='https:')return 0;"
            + FIND_FIELDS
            + "var set=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set,n=0;"
            + "function put(e,v){if(!e||!v)return;set.call(e,v);"
            + "e.dispatchEvent(new Event('input',{bubbles:true}));"
            + "e.dispatchEvent(new Event('change',{bubbles:true}));n++;}"
            + "put(U,u);put(P,p);return n;})("
            + JSONObject.quote(host) + "," + JSONObject.quote(login[0]) + "," + JSONObject.quote(login[1]) + ")";
        web.evaluateJavascript(js, r -> {
            if ("0".equals(r)) toast("এই পাতায় login-এর ঘর পাওয়া যায়নি");
        });
    }

    /** Version 0.2 kept one password per account, for these sites only. */
    private static boolean fromOldVersion(String host) {
        for (String s : new String[] {"muse.ai", "meta.com", "facebook.com", "instagram.com"}) {
            if (host.equals(s) || host.endsWith("." + s)) return true;
        }
        return false;
    }

    // ---- files

    private void download(String url, String agent, String disposition, String mime) {
        if (!URLUtil.isNetworkUrl(url)) { toast("এই ধরনের file এখনো নামানো যায় না"); return; }
        String name = URLUtil.guessFileName(url, disposition, mime);
        new AlertDialog.Builder(this).setTitle("নামাবেন?").setMessage(name + "\n" + Uri.parse(url).getHost())
            .setNegativeButton("না", null)
            .setPositiveButton("নামান", (d, w) -> {
                DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url))
                    .setTitle(name).setMimeType(mime)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                String cookies = profile.getCookieManager().getCookie(url);
                if (cookies != null) r.addRequestHeader("Cookie", cookies);
                r.addRequestHeader("User-Agent", agent);
                if (Build.VERSION.SDK_INT >= 29) {
                    r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
                } else {
                    r.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, name);
                }
                getSystemService(DownloadManager.class).enqueue(r);
                toast("নামছে…");
            }).show();
    }

    @Override protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (req != REQ_FILE) return;
        if (fileCallback == null) return;
        fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data));
        fileCallback = null;
    }

    // ---- life of the window

    @Override public void onBackPressed() {
        if (fullscreen != null) web.getWebChromeClient().onHideCustomView();
        else if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override protected void onPause() {
        super.onPause();
        if (profile == null) return;
        remember();
        profile.getCookieManager().flush(); // write the login to disk
    }

    @Override protected void onDestroy() {
        if (web != null) {
            if (web.getParent() != null) ((ViewGroup) web.getParent()).removeView(web);
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
}
