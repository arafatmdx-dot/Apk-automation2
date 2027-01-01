package com.arafat.multimuse;

import android.Manifest;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.webkit.Profile;
import androidx.webkit.ProfileStore;
import androidx.webkit.WebViewFeature;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.json.JSONException;

/** The accounts: tap to open, ⋮ or a long press for the rest. */
public class MainActivity extends BaseActivity {
    private static final int REQ_EXPORT = 1, REQ_IMPORT = 2;

    private Store store;
    private Vault vault;
    private List<Account> all;
    private final List<Account> shown = new ArrayList<>();
    private String query = "";
    /** The chosen group, or empty for all. */
    private String group = "";
    private String lastId;
    private TextView stats;
    private LinearLayout chips;
    private EditText search;
    private GridView list;
    private ImageView look;
    private Account dragged;
    private boolean moved;
    /** The password for the backup being made, while the person picks a place for the file. */
    private String backupPassword;
    private boolean backupDaily, backupBusy;
    private final RowAdapter adapter = new RowAdapter();
    private final SharedPreferences.OnSharedPreferenceChangeListener news = (p, k) -> adapter.notifyDataSetChanged();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        vault = new Vault(this);
        all = store.load();
        erasePending();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bg);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(20), dp(12), dp(6), dp(8));
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        TextView big = label("Multi Muse", 26, text);
        big.setTypeface(Typeface.DEFAULT_BOLD);
        names.addView(big);
        stats = label("", 13, sub);
        names.addView(stats);
        bar.addView(names, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(icon(R.drawable.ic_search, "খুঁজুন", v -> toggleSearch()), new LinearLayout.LayoutParams(dp(44), dp(48)));
        look = icon(R.drawable.ic_list, "দেখার ধরন", v -> {
            settings().edit().putBoolean("list", !asList()).apply();
            arrange();
        });
        bar.addView(look, new LinearLayout.LayoutParams(dp(44), dp(48)));
        bar.addView(icon(R.drawable.ic_prompt, "Prompts", v -> startActivity(new Intent(this, PromptsActivity.class))),
            new LinearLayout.LayoutParams(dp(44), dp(48)));
        TextView more = label("⋮", 24, text);
        more.setGravity(Gravity.CENTER);
        more.setContentDescription("সেটিংস");
        more.setOnClickListener(this::settingsMenu);
        bar.addView(more, new LinearLayout.LayoutParams(dp(40), dp(48)));
        root.addView(bar);

        search = new EditText(this);
        search.setHint("Account খুঁজুন");
        search.setSingleLine(true);
        search.setTextSize(16);
        search.setTextColor(text);
        search.setHintTextColor(sub);
        search.setBackground(box(card, line, 24));
        search.setPadding(dp(18), 0, dp(18), 0);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            @Override public void onTextChanged(CharSequence s, int a, int c, int d) {}
            @Override public void afterTextChanged(Editable s) { query = s.toString(); refresh(); }
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, dp(48));
        sp.setMargins(dp(16), dp(4), dp(16), dp(4));
        root.addView(search, sp);
        search.setVisibility(View.GONE);
        chips = new LinearLayout(this);
        chips.setPadding(dp(8), dp(4), dp(8), dp(4));
        root.addView(chips);

        list = tiles();
        list.setPadding(dp(12), dp(6), dp(12), dp(96)); // the last account can scroll clear of the ＋ button
        arrange();
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> openId(shown.get(pos).id));
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            if (shown.size() != all.size()) { menu(shown.get(pos)); return true; }
            // Holding and moving puts the account somewhere else; holding alone opens its menu.
            dragged = shown.get(pos);
            moved = false;
            v.startDragAndDrop(null, new View.DragShadowBuilder(v), null, 0);
            return true;
        });
        list.setOnDragListener((v, e) -> drag(e));
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView empty = label("এখানে কোনো account নেই।\nনিচে ＋ চাপুন।", 16, sub);
        empty.setGravity(Gravity.CENTER);
        root.addView(empty, new LinearLayout.LayoutParams(-1, 0, 1));
        list.setEmptyView(empty);
        // Keeps the keyboard closed until the person taps the search box.
        root.setFocusableInTouchMode(true);
        root.setDefaultFocusHighlightEnabled(false); // it would grey out the whole screen
        FrameLayout screen = new FrameLayout(this);
        screen.addView(root);
        TextView add = label("＋", 28, 0xFFFFFFFF);
        add.setGravity(Gravity.CENTER);
        add.setContentDescription("নতুন Muse account");
        add.setBackground(box(ACCENT, 0, 20));
        add.setElevation(dp(6));
        add.setOnClickListener(v -> addMuse());
        FrameLayout.LayoutParams ap = new FrameLayout.LayoutParams(dp(62), dp(62), Gravity.BOTTOM | Gravity.END);
        ap.setMargins(0, 0, dp(20), dp(20));
        screen.addView(add, ap);
        setContentView(screen);
        refresh();
    }

    /** The account screen changes names and pages, so read the list again on every return. */
    @Override protected void onStart() {
        super.onStart();
        all = store.load();
        refresh();
        store.status.registerOnSharedPreferenceChangeListener(news);
        dailyBackup();
        if (Build.VERSION.SDK_INT >= 33 && !all.isEmpty() && !settings().getBoolean("askedNotice", false)) {
            settings().edit().putBoolean("askedNotice", true).apply();
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 0);
        }
    }

    @Override protected void onStop() {
        super.onStop();
        store.status.unregisterOnSharedPreferenceChangeListener(news);
    }

    private boolean asList() { return settings().getBoolean("list", false); }

    private void arrange() {
        look.setImageResource(asList() ? R.drawable.ic_grid : R.drawable.ic_list);
        list.setNumColumns(asList() ? 1 : Math.max(3, getResources().getConfiguration().screenWidthDp / 125));
        adapter.notifyDataSetChanged();
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        arrange();
    }

    private void toggleSearch() {
        boolean show = search.getVisibility() != View.VISIBLE;
        search.setVisibility(show ? View.VISIBLE : View.GONE);
        InputMethodManager keys = getSystemService(InputMethodManager.class);
        if (show) {
            search.requestFocus();
            keys.showSoftInput(search, 0);
        } else {
            search.setText("");
            keys.hideSoftInputFromWindow(search.getWindowToken(), 0);
        }
    }

    private boolean drag(DragEvent e) {
        if (dragged == null) return false;
        if (e.getAction() == DragEvent.ACTION_DRAG_LOCATION) {
            int edge = dp(70), y = (int) e.getY();
            if (y < edge) list.smoothScrollBy(-dp(60), 120);
            else if (y > list.getHeight() - edge) list.smoothScrollBy(dp(60), 120);
            int to = list.pointToPosition((int) e.getX(), y);
            if (to >= 0 && to < shown.size() && shown.get(to) != dragged) {
                all.remove(dragged);
                all.add(to, dragged);
                moved = true;
                refresh();
            }
        } else if (e.getAction() == DragEvent.ACTION_DRAG_ENDED) {
            Account a = dragged;
            dragged = null;
            if (moved) store.save(all); else menu(a);
            adapter.notifyDataSetChanged();
        }
        return true;
    }

    private void refresh() {
        shown.clear();
        String q = query.trim().toLowerCase(Locale.ROOT);
        long newest = 0;
        lastId = null;
        for (Account a : all) {
            if (a.lastOpened > newest) { newest = a.lastOpened; lastId = a.id; }
            if ((group.isEmpty() || a.group.equals(group)) && a.name.toLowerCase(Locale.ROOT).contains(q)) shown.add(a);
        }
        long saved = settings().getLong("backupAt", 0);
        long days = (System.currentTimeMillis() - saved) / DateUtils.DAY_IN_MILLIS;
        Locale bn = new Locale("bn");
        stats.setText(String.format(bn, "%dটা account · ", all.size())
            + (settings().getBoolean("backupFailed", false) ? "⚠ backup হয়নি" : saved == 0 ? "backup নেই"
                : days < 1 ? "backup আছে" : String.format(bn, "backup %d দিন আগের", days)));
        chips.removeAllViews();
        boolean grouped = false;
        for (Account a : all) grouped |= !a.group.isEmpty();
        chips.setVisibility(grouped ? View.VISIBLE : View.GONE);
        chip("সব", "");
        for (String g : Store.GROUPS) chip(g, g);
        adapter.notifyDataSetChanged();
    }

    private void chip(String s, String g) {
        boolean on = g.equals(group);
        TextView t = label(s, 14, on ? 0xFFFFFFFF : sub);
        t.setGravity(Gravity.CENTER);
        t.setBackground(box(on ? ACCENT : card, on ? 0 : line, 18));
        t.setOnClickListener(v -> { group = g; refresh(); });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(38), 1);
        p.setMargins(dp(3), 0, dp(3), 0);
        chips.addView(t, p);
    }

    /** Brings the account screen forward, with the accounts it already has running. */
    private void openId(String id) {
        startActivity(new Intent(this, BrowserActivity.class).putExtra("id", id)
            .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
    }

    @Override public void onBackPressed() { moveTaskToBack(true); }

    // ---- one tab

    private void addMuse() {
        int n = 1;
        while (hasName(String.format(Locale.ROOT, "Muse %02d", n))) n++;
        form("নতুন Muse account", String.format(Locale.ROOT, "Muse %02d", n), group,
            0, "", (name, g, color, icon) -> {
                Account a = store.add(name, Store.MUSE, true, g);
                if (color != 0 || !icon.isEmpty()) {
                    List<Account> now = store.load();
                    Account same = store.find(now, a.id);
                    same.color = color;
                    same.icon = icon;
                    store.save(now);
                }
                openId(a.id);
            });
    }

    /** Any other site, kept apart in the same way as a Muse account. */
    private void addSite() {
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        e.setHint("যেমন: example.com");
        new AlertDialog.Builder(this).setTitle("অন্য site যোগ করুন").setView(e).setNegativeButton("বাতিল", null)
            .setPositiveButton("খুলুন", (d, w) -> {
                String url = BrowserActivity.toUrl(e.getText().toString());
                if (url == null) return;
                String host = Uri.parse(url).getHost();
                openId(store.add(host == null ? url : host, url, false, group).id);
            }).show();
    }

    private boolean hasName(String s) {
        for (Account a : all) if (a.name.equals(s)) return true;
        return false;
    }

    private interface Saved { void run(String name, String group, int color, String icon); }

    private void form(String title, String name, String g, int color, String icon, Saved done) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        EditText n = new EditText(this);
        n.setHint("নাম");
        n.setSingleLine(true);
        n.setText(name);
        String[] options = new String[Store.GROUPS.length + 1];
        options[0] = "Group ছাড়া";
        System.arraycopy(Store.GROUPS, 0, options, 1, Store.GROUPS.length);
        Spinner s = new Spinner(this);
        s.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, options));
        for (int i = 1; i < options.length; i++) if (options[i].equals(g)) s.setSelection(i);
        EditText i2 = new EditText(this);
        i2.setHint("Icon: emoji বা অক্ষর (ঐচ্ছিক)");
        i2.setSingleLine(true);
        i2.setText(icon);
        int[] picked = {color};
        LinearLayout colors = new LinearLayout(this);
        colors.setPadding(0, dp(10), 0, dp(10));
        for (int c : BADGES) {
            TextView t = label(c == color ? "✓" : "", 15, 0xFFFFFFFF);
            t.setGravity(Gravity.CENTER);
            t.setBackground(box(c, 0, 18));
            t.setOnClickListener(v -> {
                for (int k = 0; k < colors.getChildCount(); k++) ((TextView) colors.getChildAt(k)).setText("");
                t.setText("✓");
                picked[0] = c;
            });
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, dp(34), 1);
            cp.setMargins(dp(2), 0, dp(2), 0);
            colors.addView(t, cp);
        }
        box.addView(n);
        box.addView(i2);
        box.addView(colors);
        box.addView(s, new LinearLayout.LayoutParams(-1, dp(52)));
        new AlertDialog.Builder(this).setTitle(title).setView(box).setNegativeButton("বাতিল", null)
            .setPositiveButton("সেভ", (d, w) -> {
                String v = n.getText().toString().trim();
                if (v.isEmpty()) { toast("নাম দিন"); return; }
                String mark = i2.getText().toString().trim();
                // Two signs fit in the badge. Joined emoji count as more, so they get some room.
                if (mark.codePointCount(0, mark.length()) > 4) mark = mark.substring(0, mark.offsetByCodePoints(0, 2));
                done.run(v, s.getSelectedItemPosition() == 0 ? "" : options[s.getSelectedItemPosition()], picked[0], mark);
            }).show();
    }

    private void menu(Account a) {
        new AlertDialog.Builder(this).setTitle(a.name)
            .setItems(new String[] {"নাম, group, রং ও icon বদলান", a.remindAt == 0 ? "Reminder দিন" : "Reminder বাতিল করুন",
                "মুছে ফেলুন", "Home screen-এ icon বসান"}, (d, which) -> {
                if (which == 0) form("বদলান", a.name, a.group, a.color, a.icon, (name, g, color, icon) -> {
                    a.color = color;
                    a.icon = icon;
                    if (!name.equals(a.name)) a.named = true;
                    a.name = name;
                    a.group = g;
                    store.save(all);
                    renamePin(a);
                    refresh();
                });
                else if (which == 2) confirmDelete(a);
                else if (which == 3) pin(a);
                else if (a.remindAt == 0) askReminder(a);
                else setReminder(a, 0);
            }).show();
    }

    private void askReminder(Account a) {
        int[] minutes = {10, 30, 60, 180, 1440};
        new AlertDialog.Builder(this).setTitle("কখন মনে করাব?")
            .setItems(new String[] {"১০ মিনিট পরে", "৩০ মিনিট পরে", "১ ঘণ্টা পরে", "৩ ঘণ্টা পরে", "কাল এই সময়ে"},
                (d, w) -> {
                    if (Build.VERSION.SDK_INT >= 33) {
                        requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 0);
                    }
                    setReminder(a, System.currentTimeMillis() + minutes[w] * DateUtils.MINUTE_IN_MILLIS);
                }).show();
    }

    private void setReminder(Account a, long at) {
        a.remindAt = at;
        store.save(all);
        Reminders.schedule(this, a);
        refresh();
    }

    private void confirmDelete(Account a) {
        new AlertDialog.Builder(this)
            .setTitle(a.name + " মুছবেন?")
            .setMessage("এই ফোন থেকে এর login ও সেভ করা password মুছে যাবে। আসল account মুছবে না।")
            .setNegativeButton("না", null)
            .setPositiveButton("মুছুন", (d, w) -> {
                a.remindAt = 0;
                Reminders.schedule(this, a);
                all.remove(a);
                store.save(all);
                BrowserActivity.closeTab(a.id);
                vault.removeTab(a.id);
                store.forget(a.id);
                removePin(a);
                Set<String> pending = store.pendingDeletes();
                pending.add(a.profile());
                store.setPendingDeletes(pending);
                erasePending();
                refresh();
            }).show();
    }

    /**
     * A profile already used since the app started cannot be deleted until the next start.
     * Its login is wiped now, and the profile itself is removed on a later start.
     */
    private void erasePending() {
        Set<String> pending = store.pendingDeletes();
        if (pending.isEmpty() || !WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) return;
        ProfileStore ps = ProfileStore.getInstance();
        for (String p : new ArrayList<>(pending)) {
            try {
                ps.deleteProfile(p);
                pending.remove(p);
            } catch (IllegalStateException inUse) {
                Profile profile = ps.getProfile(p);
                if (profile != null) {
                    profile.getCookieManager().removeAllCookies(null);
                    profile.getCookieManager().flush();
                    profile.getWebStorage().deleteAllData();
                }
            }
        }
        store.setPendingDeletes(pending);
    }

    // ---- settings

    private void settingsMenu(View anchor) {
        PopupMenu m = new PopupMenu(this, anchor);
        String[] themes = {"ফোনের মতো", "Light", "Dark"}, zooms = {"ছোট", "স্বাভাবিক", "বড়", "আরও বড়"};
        int[] zoomValues = {90, 100, 115, 130}, liveValues = {2, 4, 8};
        String[] lives = {"২টা: battery কম খরচ", "৪টা: স্বাভাবিক", "৮টা: দ্রুত, বেশি RAM-এর ফোনে"};
        boolean notice = settings().getBoolean("notice", true);
        String[] items = {"অনেক account-এ পাঠান", "Backup বানান", "Backup থেকে ফেরান", "অন্য site যোগ করুন",
            "Theme: " + themes[settings().getInt("theme", 0)], "Muse-এর লেখার মাপ", "একসাথে কয়টা চালু থাকবে",
            "নতুন উত্তরের notification: " + (notice ? "চালু" : "বন্ধ")};
        for (int i = 0; i < items.length; i++) m.getMenu().add(0, i, i, items[i]);
        m.setOnMenuItemClickListener(i -> {
            switch (i.getItemId()) {
                case 0: sendToMany(""); break;
                case 1: askBackup(); break;
                case 2: pickFile(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), REQ_IMPORT); break;
                case 3: addSite(); break;
                case 4: new AlertDialog.Builder(this).setTitle("Theme").setItems(themes, (d, w) -> {
                    settings().edit().putInt("theme", w).apply();
                    recreate();
                }).show(); break;
                case 5: new AlertDialog.Builder(this).setTitle("Muse-এর লেখার মাপ").setItems(zooms, (d, w) -> {
                    settings().edit().putInt("zoom", zoomValues[w]).apply();
                    BrowserActivity.settingsChanged();
                }).show(); break;
                case 6: new AlertDialog.Builder(this).setTitle("একসাথে কয়টা চালু থাকবে").setItems(lives, (d, w) -> {
                    settings().edit().putInt("live", liveValues[w]).apply();
                    BrowserActivity.settingsChanged();
                    adapter.notifyDataSetChanged();
                }).show(); break;
                default:
                    settings().edit().putBoolean("notice", !notice).apply();
                    if (!notice && Build.VERSION.SDK_INT >= 33) {
                        requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 0);
                    }
            }
            return true;
        });
        m.show();
    }

    // ---- backup

    private EditText passwordBox(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return e;
    }

    private void askBackup() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        EditText one = passwordBox("Backup-এর password (কমপক্ষে ৮ অক্ষর)"), two = passwordBox("আবার লিখুন");
        CheckBox daily = new CheckBox(this);
        daily.setText("প্রতিদিন এই file নিজে নিজে নতুন হবে");
        daily.setChecked(true);
        box.addView(one);
        box.addView(two);
        box.addView(daily);
        new AlertDialog.Builder(this).setTitle("Backup বানান")
            .setMessage("Account, login, সেভ করা password আর prompt থাকবে। পরের পর্দায় Google Drive বাছুন, তাহলে ফোন হারালেও file থাকবে।\n\n"
                + "এই password ভুলে গেলে file আর খোলা যাবে না। File বা password কাউকে দেবেন না।")
            .setView(box).setNegativeButton("বাতিল", null)
            .setPositiveButton("জায়গা বাছুন", (d, w) -> {
                String p = one.getText().toString();
                if (p.length() < 8) { toast("Password কমপক্ষে ৮ অক্ষরের দিন"); return; }
                if (!p.equals(two.getText().toString())) { toast("দুটো password মেলেনি"); return; }
                backupPassword = p;
                backupDaily = daily.isChecked();
                pickFile(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE, "multimuse-backup.mmb"), REQ_EXPORT);
            }).show();
    }

    /** Keeps the chosen file fresh, because logins change over time. */
    private void dailyBackup() {
        String to = settings().getString("backupTo", "");
        if (to.isEmpty() || all.isEmpty() || backupBusy
            || System.currentTimeMillis() - settings().getLong("backupAt", 0) < DateUtils.DAY_IN_MILLIS) return;
        try {
            String[] saved = vault.get("backup");
            if (saved != null) writeBackup(Uri.parse(to), saved[1], false);
        } catch (GeneralSecurityException e) { backupDone(false, false); }
    }

    private void writeBackup(Uri file, String password, boolean tell) {
        String text;
        try { text = Backup.collect(store, vault); }
        catch (JSONException e) { backupDone(false, tell); return; }
        backupBusy = true;
        new Thread(() -> {
            boolean ok = false;
            try {
                byte[] locked = Backup.lock(text, password);
                try (OutputStream out = getContentResolver().openOutputStream(file, "wt")) {
                    if (out != null) { out.write(locked); ok = true; }
                }
            } catch (IOException | GeneralSecurityException | RuntimeException e) { ok = false; }
            boolean done = ok;
            runOnUiThread(() -> backupDone(done, tell));
        }).start();
    }

    private void backupDone(boolean ok, boolean tell) {
        backupBusy = false;
        SharedPreferences.Editor e = settings().edit().putBoolean("backupFailed", !ok);
        if (ok) e.putLong("backupAt", System.currentTimeMillis());
        e.apply();
        if (tell || !ok) toast(ok ? "Backup হয়েছে" : "Backup হয়নি। সেটিংস থেকে আবার বানান।");
        refresh();
    }

    private void askRestore(byte[] file) {
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        EditText p = passwordBox("Backup-এর password");
        box.addView(p, new LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(this).setTitle("Backup থেকে ফেরান").setView(box).setNegativeButton("বাতিল", null)
            .setPositiveButton("খুলুন", (d, w) -> {
                toast("খোলা হচ্ছে…");
                String password = p.getText().toString();
                new Thread(() -> {
                    String t = null;
                    try { t = Backup.unlock(file, password); }
                    catch (GeneralSecurityException | RuntimeException e) { /* said below */ }
                    String text = t;
                    runOnUiThread(() -> restore(text));
                }).start();
            }).show();
    }

    private void restore(String text) {
        if (text == null) { toast("Password ভুল, অথবা file নষ্ট"); return; }
        try {
            int[] n = Backup.restore(text, store, vault);
            all = store.load();
            for (Account a : all) {
                if (a.remindAt == 0) continue;
                if (a.remindAt < System.currentTimeMillis()) a.remindAt = 0; // its time passed before this phone
                else Reminders.schedule(this, a);
            }
            store.save(all);
            refresh();
            toast(n[0] + "টা account ফিরেছে" + (n[1] > 0 ? ", " + n[1] + "টা আগে থেকেই ছিল" : ""));
        } catch (JSONException | GeneralSecurityException | RuntimeException e) {
            toast("Backup ফেরানো যায়নি");
        }
    }

    private void pickFile(Intent i, int req) {
        try { startActivityForResult(i, req); }
        catch (ActivityNotFoundException e) { toast("ফাইল বাছার app পাওয়া যায়নি"); }
    }

    @Override protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri file = data.getData();
        try {
            if (req == REQ_EXPORT) {
                if (backupPassword == null) { toast("আবার চেষ্টা করুন"); return; }
                if (backupDaily) {
                    try {
                        getContentResolver().takePersistableUriPermission(file,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                        vault.put("backup", "", backupPassword);
                        settings().edit().putString("backupTo", file.toString()).apply();
                    } catch (SecurityException | GeneralSecurityException e) {
                        settings().edit().remove("backupTo").apply();
                        toast("এই জায়গায় প্রতিদিন নিজে নিজে backup হবে না");
                    }
                } else settings().edit().remove("backupTo").apply();
                writeBackup(file, backupPassword, true);
                backupPassword = null;
            } else {
                ByteArrayOutputStream buf = new ByteArrayOutputStream();
                try (InputStream in = getContentResolver().openInputStream(file)) {
                    byte[] b = new byte[8192];
                    for (int n; (n = in.read(b)) > 0; ) {
                        buf.write(b, 0, n);
                        if (buf.size() > 20_000_000) throw new IOException("Too large");
                    }
                }
                if (Backup.isLocked(buf.toByteArray())) { askRestore(buf.toByteArray()); return; }
                int[] added = store.importJson(new String(buf.toByteArray(), StandardCharsets.UTF_8));
                all = store.load();
                refresh();
                toast(added[0] + "টা account, " + added[1] + "টা prompt যোগ হয়েছে। Login আবার করতে হবে।");
            }
        } catch (IOException | JSONException e) {
            toast("এটা এই app-এর backup file নয়");
        }
    }

    // ---- the list

    private class RowAdapter extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int i) { return shown.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public View getView(int i, View old, ViewGroup parent) {
            Account a = shown.get(i);
            boolean last = a.id.equals(lastId);
            if (!asList()) {
                View t = tile(store, a, last, v -> menu(a));
                if (a == dragged) t.setAlpha(0.3f);
                return t;
            }
            LinearLayout outer = new LinearLayout(MainActivity.this);
            if (a == dragged) outer.setAlpha(0.3f);
            LinearLayout row = new LinearLayout(MainActivity.this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), 0, dp(10));
            row.setBackground(box(card, last ? strong : 0, 18));
            row.addView(fullBadge(store, a, 50, card), new LinearLayout.LayoutParams(dp(50), dp(50)));

            LinearLayout words = new LinearLayout(MainActivity.this);
            words.setOrientation(LinearLayout.VERTICAL);
            words.setPadding(dp(12), 0, 0, 0);
            TextView name = label(a.name, 17, text);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            words.addView(name);
            String when = (a.group.isEmpty() ? "" : a.group + " · ") + (a.lastOpened == 0 ? "এখনো খোলেননি"
                : (last ? "শেষ খোলা: " : "") + (System.currentTimeMillis() - a.lastOpened < DateUtils.MINUTE_IN_MILLIS
                    ? "এইমাত্র" : DateUtils.getRelativeTimeSpanString(a.lastOpened,
                        System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)));
            words.addView(label(when, 13, last ? strong : sub));
            int left = store.left(a.id);
            if (left >= 0) words.addView(label(String.format(new Locale("bn"), "এই সপ্তাহের %d%% বাকি", left)
                + (store.reset(a.id).isEmpty() ? "" : " · reset " + store.reset(a.id)), 13, sub));
            if (a.remindAt != 0) words.addView(label("⏰ " + DateUtils.formatDateTime(MainActivity.this, a.remindAt,
                DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_ABBREV_ALL), 13, strong));
            row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));

            TextView more = label("⋮", 24, sub);
            more.setGravity(Gravity.CENTER);
            more.setContentDescription(a.name + " মেনু");
            more.setOnClickListener(v -> menu(a));
            row.addView(more, new LinearLayout.LayoutParams(dp(48), dp(48)));
            outer.addView(row, new LinearLayout.LayoutParams(-1, -2));
            return outer;
        }
    }
}
