package com.arafat.multimuse;

import android.Manifest;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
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
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.webkit.Profile;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The browser window. Each tab runs in its own isolated profile. A few tabs stay running at
 * once, so switching is instant, and two can be shown together.
 */
public class BrowserActivity extends BaseActivity {
    private static final int REQ_FILE = 1, REQ_PROMPT = 2, REQ_ACCESS = 3;
    /** Tabs kept running. More than this makes ordinary phones run out of memory. */
    private static final int MAX_LIVE = 4;
    /** The window that is open now, so that deleting a tab in the list can stop it here. */
    private static BrowserActivity open;

    /** A tab that is running. */
    private static class Live {
        final String id;
        final WebView web;
        final FrameLayout box;
        Live(String id, WebView web, FrameLayout box) { this.id = id; this.web = web; this.box = box; }
    }

    /** Puts text where the person was typing, or in the page's message box. It never sends. */
    private static final String INSERT =
        "(function(t){function ok(e){return e&&e.offsetParent!==null&&!e.disabled&&!e.readOnly"
        + "&&(e.tagName==='TEXTAREA'||e.isContentEditable);}"
        + "var a=document.activeElement,l=Array.from(document.querySelectorAll("
        + "'textarea,[contenteditable=\"\"],[contenteditable=true],[contenteditable=plaintext-only]')).filter(ok);"
        + "var e=ok(a)?a:l[l.length-1];if(!e)return 0;e.focus();"
        + "return document.execCommand('insertText',false,t)?1:0;})(";
    /** Finds the login boxes on a page. Shared by saving and filling. */
    private static final String FIND_FIELDS =
        "function vis(q){return Array.from(document.querySelectorAll(q))"
        + ".filter(function(e){return e.offsetParent!==null&&!e.disabled;})[0];}"
        + "var P=vis('input[type=password]');"
        + "var U=vis('input[type=email],input[autocomplete~=username],input[name=email],input[name=username]')"
        + "||(P?vis('input[type=text],input[type=tel]'):null);";

    private Store store;
    private Vault vault;
    private final Map<String, Live> live = new LinkedHashMap<>(); // least recently used first
    private Live active;
    /** The second tab on a split screen, or null. */
    private Live other;
    /** The active tab, repeated here because nearly everything below works on it. */
    private String id;
    private WebView web;
    private LinearLayout pages;
    private LinearLayout dockTabs;
    private HorizontalScrollView dockScroll;
    private View dock;
    private PermissionRequest access;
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
        open = this;
        buildScreen();
        show(getIntent().getStringExtra("id"));
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        if (pages != null && i.hasExtra("id")) show(i.getStringExtra("id"));
    }

    // ---- running tabs

    /** Starts a tab in its own profile. */
    private Live start(Account tab) {
        WebView w = new WebView(this);
        WebViewCompat.setProfile(w, tab.profile()); // must come before any other use
        Profile p = WebViewCompat.getProfile(w);
        p.getCookieManager().setAcceptCookie(true);
        p.getCookieManager().setAcceptThirdPartyCookies(w, true);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        if (tab.pc && !PcMode.apply(this, w)) {
            toast("PC mode পুরো কাজ করতে Play Store থেকে Android System WebView update করুন");
        }
        FrameLayout box = new FrameLayout(this);
        box.addView(w, new FrameLayout.LayoutParams(-1, -1));
        pages.addView(box, new LinearLayout.LayoutParams(-1, 0, 1));
        Live l = new Live(tab.id, w, box);
        live.put(tab.id, l);
        connectPage(l);
        w.loadUrl(tab.url);
        return l;
    }

    /** Shows a tab in place of the active one. On a split screen the other half stays. */
    private void show(String wanted) {
        Account tab = store.find(store.load(), wanted);
        if (tab == null) { toList(); return; }
        if (active != null && active.id.equals(wanted)) { drawDock(); return; }
        if (other != null && other.id.equals(wanted)) { activate(other); return; }
        closeFullscreen();
        if (active != null) remember(active);
        Live l = live.get(wanted);
        active = l != null ? l : start(tab);
        store.opened(wanted);
        settle();
    }

    /** On a split screen, makes the touched half the one that the buttons act on. */
    private void activate(Live l) {
        if (l == active || l != other) return;
        other = active;
        active = l;
        settle();
    }

    private void settle() {
        id = active.id;
        web = active.web;
        live.remove(id);
        live.put(id, active);
        getIntent().putExtra("id", id);
        for (Live l : new ArrayList<>(live.values())) {
            if (live.size() <= MAX_LIVE) break;
            if (l != active && l != other) stop(l);
        }
        for (Live l : live.values()) {
            l.box.setVisibility(l == active || l == other ? View.VISIBLE : View.GONE);
            int edge = other == null ? 0 : dp(2);
            l.box.setPadding(edge, edge, edge, edge);
            l.box.setBackgroundColor(l == active ? 0xFFE0A030 : 0xFF6F8086);
        }
        address.clearFocus();
        showAddress(web.getUrl());
        progress.setVisibility(web.getProgress() < 100 ? View.VISIBLE : View.INVISIBLE);
        drawDock();
    }

    /** Stops a tab. Its login and page stay saved. */
    private void stop(Live l) {
        remember(l);
        live.remove(l.id);
        pages.removeView(l.box);
        l.box.removeAllViews();
        l.web.destroy();
    }

    /** Called by the list before it erases a deleted tab. */
    static void closeTab(String gone) {
        if (open == null) return;
        Live l = open.live.get(gone);
        if (l == null) return;
        open.closeFullscreen();
        if (l == open.other) open.other = null;
        if (l == open.active) { open.active = open.other; open.other = null; }
        open.stop(l);
        if (open.active != null) open.settle();
        else { open.finish(); }
    }

    private void toList() {
        startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
        if (active == null) finish();
    }

    private void toggleSplit() {
        if (other != null) { other = null; settle(); return; }
        List<Account> all = store.load();
        all.removeIf(a -> a.id.equals(id));
        if (all.isEmpty()) { toast("আরেকটা ট্যাব খুলুন, তারপর দুটো পাশাপাশি দেখা যাবে"); return; }
        String[] names = new String[all.size()];
        for (int i = 0; i < names.length; i++) names[i] = all.get(i).name;
        new AlertDialog.Builder(this).setTitle("সাথে কোন ট্যাব দেখবেন?").setItems(names, (d, w) -> {
            Live l = live.get(all.get(w).id);
            other = l != null ? l : start(all.get(w));
            store.opened(other.id);
            settle();
        }).show();
    }

    // ---- the screen

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xFF1F4E5F);
        bar.setPadding(dp(4), dp(4), dp(4), dp(4));

        bar.addView(barButton("☰", "ট্যাবের তালিকা", v -> toList()));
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
        address.setOnFocusChangeListener((v, focused) -> { if (!focused && web != null) showAddress(web.getUrl()); });
        bar.addView(address, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        bar.addView(barButton("＋", "নতুন ট্যাব", v -> {
            show(store.newTab());
        }));
        bar.addView(barButton("⋮", "মেনু", this::showMenu));
        root.addView(bar);

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        root.addView(progress, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));
        pages = new LinearLayout(this);
        pages.setOrientation(LinearLayout.VERTICAL);
        root.addView(pages, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        root.addView(buildDock());

        frame = new FrameLayout(this);
        frame.addView(root);
        setContentView(frame);
        // The keyboard needs the room, so the bottom bar steps aside while it is open.
        frame.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            Rect seen = new Rect();
            frame.getWindowVisibleDisplayFrame(seen);
            int want = seen.height() < frame.getRootView().getHeight() * 3 / 4 ? View.GONE : View.VISIBLE;
            if (dock.getVisibility() != want) dock.setVisibility(want);
        });
    }

    private View buildDock() {
        LinearLayout d = new LinearLayout(this);
        d.setGravity(Gravity.CENTER_VERTICAL);
        d.setBackgroundColor(0xFF173B48);
        dockTabs = new LinearLayout(this);
        dockScroll = new HorizontalScrollView(this);
        dockScroll.setHorizontalScrollBarEnabled(false);
        dockScroll.addView(dockTabs);
        d.addView(dockScroll, new LinearLayout.LayoutParams(0, -2, 1));
        d.addView(barButton("✎", "Prompt বসান", v -> startActivityForResult(
            new Intent(this, PromptsActivity.class).putExtra("pick", true), REQ_PROMPT)));
        d.addView(barButton("⊟", "Split screen", v -> toggleSplit()));
        dock = d;
        return d;
    }

    /** The bottom bar: every tab, one tap away. */
    private void drawDock() {
        dockTabs.removeAllViews();
        for (Account a : store.load()) {
            boolean on = a.id.equals(id);
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(dp(4), dp(5), dp(4), dp(5));
            if (on) cell.setBackground(box(0xFF2F6477, 0xFF8CCBD6, 10));
            TextView badge = label("", 13, Color.WHITE);
            paintBadge(badge, a);
            cell.addView(badge, new LinearLayout.LayoutParams(dp(30), dp(30)));
            TextView name = label(a.name, 11, on ? Color.WHITE : 0xFFBFD2D8);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setGravity(Gravity.CENTER);
            cell.addView(name, new LinearLayout.LayoutParams(-1, -2));
            cell.setContentDescription("ট্যাব " + a.name);
            cell.setOnClickListener(v -> show(a.id));
            dockTabs.addView(cell, new LinearLayout.LayoutParams(dp(68), -2));
            if (on) dockScroll.post(() -> dockScroll.smoothScrollTo(
                cell.getLeft() - (dockScroll.getWidth() - cell.getWidth()) / 2, 0));
        }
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

    private void connectPage(Live l) {
        l.web.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) activate(l);
            return false;
        });
        l.web.setWebViewClient(new WebViewClient() {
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
                if (l == active && !address.hasFocus()) showAddress(url);
            }
            @Override public void onPageFinished(WebView v, String url) { remember(l); }
            @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                // The phone ran short of memory: drop this page instead of closing the whole app.
                boolean first = l == active;
                if (l == other) other = null;
                if (live.get(l.id) == l) live.remove(l.id);
                pages.removeView(l.box);
                l.box.removeAllViews();
                v.destroy();
                if (first) {
                    active = null;
                    show(l.id);
                } else if (active != null) settle();
                return true;
            }
        });
        l.web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) {
                if (l != active) return;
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
            @Override public void onPermissionRequest(PermissionRequest r) { askAccess(r); }
            @Override public void onPermissionRequestCanceled(PermissionRequest r) { if (access == r) access = null; }
            @Override public void onShowCustomView(View view, CustomViewCallback cb) {
                if (fullscreen != null) { cb.onCustomViewHidden(); return; }
                fullscreen = view;
                fullscreenCallback = cb;
                view.setBackgroundColor(Color.BLACK);
                frame.addView(view, new FrameLayout.LayoutParams(-1, -1));
                getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            }
            @Override public void onHideCustomView() { closeFullscreen(); }
        });
        l.web.setDownloadListener((url, agent, disposition, mime, size) -> download(l, url, agent, disposition, mime));
    }

    private void closeFullscreen() {
        if (fullscreen == null) return;
        frame.removeView(fullscreen);
        fullscreen = null;
        getWindow().getDecorView().setSystemUiVisibility(0);
        fullscreenCallback.onCustomViewHidden();
    }

    // ---- microphone and camera

    private void askAccess(PermissionRequest r) {
        List<String> need = new ArrayList<>();
        String what = "";
        for (String x : r.getResources()) {
            if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(x)) {
                need.add(Manifest.permission.RECORD_AUDIO);
                what += " mic";
            } else if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(x)) {
                need.add(Manifest.permission.CAMERA);
                what += " camera";
            }
        }
        if (need.isEmpty() || access != null) { r.deny(); return; }
        access = r;
        new AlertDialog.Builder(this).setTitle(r.getOrigin().getHost())
            .setMessage("এই site ব্যবহার করতে চায়:" + what)
            .setOnCancelListener(d -> refuse(r))
            .setNegativeButton("না", (d, w) -> refuse(r))
            .setPositiveButton("দিন", (d, w) -> requestPermissions(need.toArray(new String[0]), REQ_ACCESS)).show();
    }

    private void refuse(PermissionRequest r) {
        if (access != r) return;
        access = null;
        r.deny();
    }

    @Override public void onRequestPermissionsResult(int req, String[] names, int[] results) {
        super.onRequestPermissionsResult(req, names, results);
        if (req != REQ_ACCESS || access == null) return;
        List<String> give = new ArrayList<>();
        for (String x : access.getResources()) {
            String p = PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(x) ? Manifest.permission.RECORD_AUDIO
                : PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(x) ? Manifest.permission.CAMERA : null;
            if (p != null && checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED) give.add(x);
        }
        PermissionRequest r = access;
        access = null;
        if (give.isEmpty()) r.deny(); else r.grant(give.toArray(new String[0]));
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
    private void remember(Live l) {
        String url = l.web.getUrl();
        if (url == null || !(url.startsWith("https://") || url.startsWith("http://"))) return;
        List<Account> all = store.load();
        Account tab = store.find(all, l.id);
        if (tab == null) return;
        tab.url = url;
        String title = l.web.getTitle();
        boolean renamed = !tab.named && title != null && !title.trim().isEmpty() && !title.trim().equals(tab.name);
        if (renamed) tab.name = title.trim();
        store.save(all);
        if (renamed && active != null) drawDock();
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
                Live l = active;
                active = null;
                stop(l);
                show(l.id);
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
                drawDock();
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

    private void download(Live l, String url, String agent, String disposition, String mime) {
        if (!URLUtil.isNetworkUrl(url)) { toast("এই ধরনের file এখনো নামানো যায় না"); return; }
        String name = URLUtil.guessFileName(url, disposition, mime);
        new AlertDialog.Builder(this).setTitle("নামাবেন?").setMessage(name + "\n" + Uri.parse(url).getHost())
            .setNegativeButton("না", null)
            .setPositiveButton("নামান", (d, w) -> {
                DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url))
                    .setTitle(name).setMimeType(mime)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                String cookies = WebViewCompat.getProfile(l.web).getCookieManager().getCookie(url);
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
        if (req == REQ_PROMPT && result == RESULT_OK && data != null && web != null) {
            insertPrompt(data.getStringExtra("text"));
        }
        if (req != REQ_FILE) return;
        if (fileCallback == null) return;
        fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data));
        fileCallback = null;
    }

    // ---- life of the window

    private void insertPrompt(String t) {
        web.requestFocus();
        web.evaluateJavascript(INSERT + JSONObject.quote(t) + ")", r -> {
            if ("1".equals(r)) return;
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("prompt", t));
            toast("লেখার ঘর পাওয়া যায়নি। Copy হয়েছে, নিজে paste করুন।");
        });
    }

    @Override public void onBackPressed() {
        if (fullscreen != null) closeFullscreen();
        else if (web != null && web.canGoBack()) web.goBack();
        else toList();
    }

    @Override protected void onPause() {
        super.onPause();
        for (Live l : live.values()) {
            remember(l);
            WebViewCompat.getProfile(l.web).getCookieManager().flush(); // write the login to disk
        }
    }

    @Override protected void onDestroy() {
        if (open == this) open = null;
        web = null;
        active = null;
        other = null;
        for (Live l : new ArrayList<>(live.values())) stop(l);
        super.onDestroy();
    }
}
