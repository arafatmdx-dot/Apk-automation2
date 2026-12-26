package com.arafat.multimuse;

import android.Manifest;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.SubMenu;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ListView;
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
 * One account, shown like an app of its own: no address bar and no tabs, only a slim bar in the
 * page's own colour. Each account runs in its own isolated profile. A few stay running at once,
 * so switching is instant, and two can be shown together.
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
        /** The page's colour, which the bar takes over. */
        int color;
        /** Covers the page while it first loads, and when there is no internet. */
        View cover;
        boolean failed;
        Live(String id, WebView web, FrameLayout box, int color) {
            this.id = id; this.web = web; this.box = box; this.color = color;
        }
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

    /** The colour at the top of the page as "r,g,b". A canvas turns any CSS colour into numbers. */
    private static final String PAGE_COLOR =
        "(function(){var x=document.createElement('canvas');x.width=x.height=1;x=x.getContext('2d');"
        + "function solid(e){x.clearRect(0,0,1,1);x.fillStyle=getComputedStyle(e).backgroundColor;"
        + "x.fillRect(0,0,1,1);var c=x.getImageData(0,0,1,1).data;return c[3]>250?c[0]+','+c[1]+','+c[2]:'';}"
        + "var e=document.elementFromPoint(innerWidth/2,3),r='';for(;e&&!r;e=e.parentElement)r=solid(e);"
        // The body's colour fills the whole window, even where the body itself does not reach.
        + "return r||(document.body?solid(document.body):'')||'255,255,255';})()";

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
    private LinearLayout bar;
    private TextView badge, title, site;
    private final List<TextView> barTexts = new ArrayList<>();
    private PermissionRequest access;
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
        // Only a computer-wide page needs pinching; one that fits should stay put like an app.
        boolean wide = tab.pc && tab.wide;
        s.setSupportZoom(wide);
        s.setBuiltInZoomControls(wide);
        s.setDisplayZoomControls(false);
        w.setVerticalScrollBarEnabled(false);
        w.setHorizontalScrollBarEnabled(false);
        w.setOverScrollMode(View.OVER_SCROLL_NEVER);
        w.setBackgroundColor(bg);
        if (tab.pc && !PcMode.apply(this, w, tab.wide)) {
            toast("PC mode পুরো কাজ করতে Play Store থেকে Android System WebView update করুন");
        }
        FrameLayout box = new FrameLayout(this);
        box.addView(w, new FrameLayout.LayoutParams(-1, -1));
        pages.addView(box, new LinearLayout.LayoutParams(-1, 0, 1));
        Live l = new Live(tab.id, w, box, bg);
        live.put(tab.id, l);
        connectPage(l);
        coverLoading(l, tab);
        w.loadUrl(tab.url);
        return l;
    }

    // ---- what is shown instead of a page that is not there yet

    private LinearLayout newCover(Live l) {
        uncover(l);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        c.setPadding(dp(32), 0, dp(32), dp(48));
        c.setBackgroundColor(bg);
        c.setClickable(true);
        l.cover = c;
        l.box.addView(c, new FrameLayout.LayoutParams(-1, -1));
        return c;
    }

    private void coverLoading(Live l, Account a) {
        LinearLayout c = newCover(l);
        TextView b = label("", 30, Color.WHITE);
        paintBadge(b, a);
        c.addView(b, new LinearLayout.LayoutParams(dp(84), dp(84)));
        TextView n = label(a.name, 20, text);
        n.setGravity(Gravity.CENTER);
        n.setPadding(0, dp(14), 0, dp(18));
        c.addView(n);
        c.addView(new ProgressBar(this), new LinearLayout.LayoutParams(dp(32), dp(32)));
    }

    private void coverFailed(Live l) {
        l.failed = true;
        l.color = bg;
        if (l == active) paintBar();
        LinearLayout c = newCover(l);
        TextView t = label("খোলা যাচ্ছে না", 20, text);
        t.setGravity(Gravity.CENTER);
        c.addView(t);
        TextView why = label("Internet চালু আছে কিনা দেখুন। আপনার login ঠিক আছে।", 15, sub);
        why.setGravity(Gravity.CENTER);
        why.setPadding(0, dp(8), 0, dp(20));
        c.addView(why);
        TextView again = label("আবার চেষ্টা করুন", 16, Color.WHITE);
        again.setGravity(Gravity.CENTER);
        again.setBackground(box(ACCENT, 0, 24));
        again.setOnClickListener(v -> reload(l));
        c.addView(again, new LinearLayout.LayoutParams(dp(200), dp(48)));
    }

    private void uncover(Live l) {
        if (l.cover != null) l.box.removeView(l.cover);
        l.cover = null;
    }

    private void reload(Live l) {
        Account a = store.find(store.load(), l.id);
        if (l.failed && a != null) coverLoading(l, a);
        l.failed = false;
        l.web.reload();
    }

    private void open(String url) {
        active.failed = false;
        uncover(active);
        web.loadUrl(url);
    }

    /** Asks the page for its colour, so that the bar looks like part of it. */
    private void readColor(Live l) {
        if (l.failed || live.get(l.id) != l) return;
        l.web.evaluateJavascript(PAGE_COLOR, r -> {
            String[] c = r == null ? new String[0] : r.replace("\"", "").split(",");
            if (c.length != 3 || l.failed) return;
            l.color = Color.rgb(Integer.parseInt(c[0]), Integer.parseInt(c[1]), Integer.parseInt(c[2]));
            if (l == active) paintBar();
        });
    }

    /** Shows a tab in place of the active one. On a split screen the other half stays. */
    private void show(String wanted) {
        Account tab = store.find(store.load(), wanted);
        if (tab == null) { toList(); return; }
        if (active != null && active.id.equals(wanted)) return;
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
            // On a split screen the edge shows which half the bar belongs to.
            int edge = other == null ? 0 : dp(2);
            l.box.setPadding(edge, edge, edge, edge);
            l.box.setBackgroundColor(l == active ? 0xFFE0A030 : 0xFF6F8086);
        }
        showProgress(web.getProgress());
        drawBar();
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
        if (all.isEmpty()) { toast("আরেকটা account যোগ করুন, তারপর দুটো পাশাপাশি দেখা যাবে"); return; }
        String[] names = new String[all.size()];
        for (int i = 0; i < names.length; i++) names[i] = all.get(i).name;
        new AlertDialog.Builder(this).setTitle("সাথে কোন account দেখবেন?").setItems(names, (d, w) -> {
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
        bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(barButton("‹", "সব account", v -> toList()));

        LinearLayout who = new LinearLayout(this);
        who.setGravity(Gravity.CENTER_VERTICAL);
        who.setContentDescription("Account বদলান");
        who.setOnClickListener(v -> switcher());
        badge = label("", 13, Color.WHITE);
        who.addView(badge, new LinearLayout.LayoutParams(dp(30), dp(30)));
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(dp(10), 0, dp(4), 0);
        title = label("", 17, text);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        site = label("", 12, sub);
        site.setSingleLine(true);
        site.setEllipsize(TextUtils.TruncateAt.START); // the end of a site's name is the part to trust
        words.addView(title);
        words.addView(site);
        who.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        barTexts.add(title);
        barTexts.add(site);
        bar.addView(who, new LinearLayout.LayoutParams(0, dp(50), 1));
        bar.addView(barButton("✎", "Prompt বসান", v -> startActivityForResult(
            new Intent(this, PromptsActivity.class).putExtra("pick", true), REQ_PROMPT)));
        bar.addView(barButton("⋮", "মেনু", this::showMenu));
        root.addView(bar);

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        root.addView(progress, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2)));
        pages = new LinearLayout(this);
        pages.setOrientation(LinearLayout.VERTICAL);
        root.addView(pages, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        frame = new FrameLayout(this);
        frame.addView(root);
        setContentView(frame);
    }

    private void showProgress(int p) {
        progress.setProgress(p);
        // The loading screen has its own spinner.
        progress.setVisibility(p < 100 && active.cover == null ? View.VISIBLE : View.INVISIBLE);
    }

    private void drawBar() {
        Account a = store.find(store.load(), id);
        if (a == null) return;
        paintBadge(badge, a);
        title.setText(a.name + "  ▾");
        drawSite(a);
        paintBar();
    }

    /**
     * On the account's own site only its name shows. Anywhere else, such as another company's
     * login page, the site shows too, so that a password is never typed blind.
     */
    private void drawSite(Account a) {
        String url = web.getUrl();
        Uri u = Uri.parse(url == null || !url.startsWith("http") ? "" : url);
        String host = u.getHost(), home = Uri.parse(a.home).getHost();
        if (home != null) home = key(home);
        boolean own = host == null || home != null && "https".equals(u.getScheme())
            && (host.equals(home) || host.endsWith("." + home));
        site.setVisibility(own ? View.GONE : View.VISIBLE);
        if (!own) site.setText(("https".equals(u.getScheme()) ? "🔒 " : "⚠ নিরাপদ নয় · ") + host);
    }

    private void paintBar() {
        bar.setBackgroundColor(active.color);
        frame.setBackgroundColor(active.color);
        int ink = isLight(active.color) ? 0xFF1D2629 : 0xFFF2F5F6;
        for (TextView t : barTexts) t.setTextColor(ink);
        if (fullscreen == null) paintBars(active.color);
    }

    /** Every account in a sheet from the bottom, one tap away. */
    private void switcher() {
        List<Account> all = store.load();
        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(8), dp(16), dp(8), dp(16));
        sheet.setBackground(box(card, 0, 22));
        TextView head = label("Account বদলান", 18, text);
        head.setPadding(dp(12), 0, 0, dp(8));
        sheet.addView(head);
        ListView list = new ListView(this);
        list.setDivider(null);
        list.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return all.size(); }
            @Override public Object getItem(int i) { return all.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View old, ViewGroup parent) {
                Account a = all.get(i);
                LinearLayout row = new LinearLayout(BrowserActivity.this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(12), dp(8), dp(12), dp(8));
                TextView b = label("", 15, Color.WHITE);
                paintBadge(b, a);
                row.addView(b, new LinearLayout.LayoutParams(dp(40), dp(40)));
                TextView n = label(a.name, 17, a.id.equals(id) ? strong : text);
                n.setSingleLine(true);
                n.setEllipsize(TextUtils.TruncateAt.END);
                n.setPadding(dp(14), 0, 0, 0);
                row.addView(n, new LinearLayout.LayoutParams(0, -2, 1));
                if (a.id.equals(id)) row.addView(label("✓", 18, strong));
                return row;
            }
        });
        list.setOnItemClickListener((p, v, i, x) -> { d.dismiss(); show(all.get(i).id); });
        int room = getResources().getDisplayMetrics().heightPixels * 6 / 10;
        sheet.addView(list, new LinearLayout.LayoutParams(-1, Math.min(all.size() * dp(56), room)));
        d.setContentView(sheet);
        Window w = d.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.setLayout(-1, -2);
        w.setGravity(Gravity.BOTTOM);
        w.setWindowAnimations(android.R.style.Animation_InputMethod);
        d.show();
        for (int i = 0; i < all.size(); i++) if (all.get(i).id.equals(id)) list.setSelection(Math.max(0, i - 2));
    }

    private Button barButton(String text, String description, View.OnClickListener l) {
        Button b = new Button(this, null, android.R.attr.borderlessButtonStyle);
        b.setText(text);
        b.setTextSize(22);
        barTexts.add(b);
        b.setContentDescription(description);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(0, 0, 0, 0);
        b.setOnClickListener(l);
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(46), dp(50)));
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
                if (l == active) drawBar();
                v.postDelayed(() -> readColor(l), 500); // a page inside the site can have another colour
            }
            @Override public void onPageCommitVisible(WebView v, String url) {
                if (l.failed) return;
                uncover(l);
                readColor(l);
            }
            @Override public void onPageFinished(WebView v, String url) {
                if (!l.failed) uncover(l);
                remember(l);
                readColor(l);
                if (l == active) drawBar();
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame()) coverFailed(l);
            }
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
                if (l == active) showProgress(p);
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
        paintBars(active == null ? bg : active.color);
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

    /** For the rare case that the person wants another page in this account. */
    private void askAddress() {
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        e.setHint("ঠিকানা বা search লিখুন");
        e.setText(web.getUrl());
        e.setSelectAllOnFocus(true);
        new AlertDialog.Builder(this).setTitle("অন্য পাতা খুলুন").setView(e).setNegativeButton("বাতিল", null)
            .setPositiveButton("খুলুন", (d, w) -> {
                String url = toUrl(e.getText().toString());
                if (url != null && active != null) open(url);
            }).show();
    }

    private void goHome() {
        Account a = store.find(store.load(), id);
        if (a == null) return;
        Uri u = Uri.parse(a.url);
        open(a.home.isEmpty() ? u.getScheme() + "://" + u.getAuthority() : a.home);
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

    /** Saves where this tab is, so that it opens on the same page next time. */
    private void remember(Live l) {
        String url = l.web.getUrl();
        if (l.failed || url == null || !(url.startsWith("https://") || url.startsWith("http://"))) return;
        List<Account> all = store.load();
        Account tab = store.find(all, l.id);
        if (tab == null) return;
        tab.url = url;
        String title = l.web.getTitle();
        boolean renamed = !tab.named && title != null && !title.trim().isEmpty() && !title.trim().equals(tab.name);
        if (renamed) tab.name = title.trim();
        store.save(all);
        if (renamed && l == active) drawBar();
    }

    private void showMenu(View anchor) {
        Account tab = store.find(store.load(), id);
        if (tab == null) return;
        PopupMenu m = new PopupMenu(this, anchor);
        String[] items = {"শুরুর পাতা", "Refresh", "নাম বদলান", "Home screen-এ icon বসান",
            other == null ? "Split screen" : "Split screen বন্ধ", "Password বসান", "Password সেভ করুন"};
        for (int i = 0; i < items.length; i++) m.getMenu().add(0, i, i, items[i]);
        SubMenu more = m.getMenu().addSubMenu(0, 100, 100, "আরও");
        if (tab.pc) more.add(0, 7, 0, tab.wide ? "পাতা ফোনের মাপে দেখুন" : "পাতা PC-র মাপে দেখুন");
        more.add(0, 8, 1, tab.pc ? "PC mode বন্ধ করুন" : "PC mode চালু করুন");
        more.add(0, 9, 2, "সামনের পাতা").setEnabled(web.canGoForward());
        more.add(0, 10, 3, "অন্য পাতা খুলুন");
        more.add(0, 11, 4, "Link share করুন");
        m.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 0: goHome(); break;
                case 1: reload(active); break;
                case 2: rename(); break;
                case 3: pin(tab); break;
                case 4: toggleSplit(); break;
                case 5: fillLogin(); break;
                case 6: readLogin(); break;
                case 7: switchWidth(); break;
                case 8: switchMode(); break;
                case 9: web.goForward(); break;
                case 10: askAddress(); break;
                case 11:
                    if (web.getUrl() != null) startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND)
                        .setType("text/plain").putExtra(Intent.EXTRA_TEXT, web.getUrl()), null));
                    break;
                default: return false; // opens the submenu
            }
            return true;
        });
        m.show();
    }

    /** Phone width or computer width. The site sees the same device either way, so logins stay. */
    private void switchWidth() {
        List<Account> all = store.load();
        Account tab = store.find(all, id);
        if (tab == null) return;
        tab.wide = !tab.wide;
        store.save(all);
        restart();
    }

    /** Starts the active account again with its new settings, in the same half of a split screen. */
    private void restart() {
        Live l = active;
        active = null;
        stop(l);
        show(l.id);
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
                restart();
            }).show();
    }

    private void rename() {
        List<Account> all = store.load();
        Account tab = store.find(all, id);
        if (tab == null) return;
        EditText name = new EditText(this);
        name.setSingleLine(true);
        name.setText(tab.name);
        new AlertDialog.Builder(this).setTitle("Account-এর নাম").setView(name)
            .setNegativeButton("বাতিল", null)
            .setPositiveButton("সেভ", (d, w) -> {
                String n = name.getText().toString().trim();
                if (n.isEmpty()) return;
                tab.name = n;
                tab.named = true;
                store.save(all);
                renamePin(tab);
                drawBar();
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
        new AlertDialog.Builder(this).setTitle(key(host)).setMessage("শুধু এই account-এর জন্য সেভ হবে").setView(box)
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
        if (login == null) { toast("এই account-এ " + key(host) + "-এর password সেভ নেই"); return; }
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
        else if (web != null && web.canGoBack()) {
            active.failed = false;
            uncover(active);
            web.goBack();
        }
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
