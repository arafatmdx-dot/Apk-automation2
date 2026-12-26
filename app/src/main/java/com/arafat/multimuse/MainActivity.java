package com.arafat.multimuse;

import android.Manifest;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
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
    private final RowAdapter adapter = new RowAdapter();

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
        TextView prompts = label("Prompts", 15, strong);
        prompts.setGravity(Gravity.CENTER);
        prompts.setPadding(dp(14), 0, dp(14), 0);
        prompts.setBackground(box(card, line, 20));
        prompts.setOnClickListener(v -> startActivity(new Intent(this, PromptsActivity.class)));
        bar.addView(prompts, new LinearLayout.LayoutParams(-2, dp(40)));
        TextView more = label("⋮", 24, text);
        more.setGravity(Gravity.CENTER);
        more.setContentDescription("সেটিংস");
        more.setOnClickListener(this::settingsMenu);
        bar.addView(more, new LinearLayout.LayoutParams(dp(48), dp(48)));
        root.addView(bar);

        EditText search = new EditText(this);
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
        chips = new LinearLayout(this);
        chips.setPadding(dp(8), dp(4), dp(8), dp(4));
        root.addView(chips);

        ListView list = new ListView(this);
        list.setDivider(null);
        list.setClipToPadding(false);
        list.setPadding(0, dp(4), 0, dp(96)); // the last account can scroll clear of the ＋ button
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> openId(shown.get(pos).id));
        list.setOnItemLongClickListener((p, v, pos, id) -> { menu(shown.get(pos)); return true; });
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
    }

    private void refresh() {
        shown.clear();
        String q = query.trim().toLowerCase(Locale.ROOT);
        long newest = 0, today = System.currentTimeMillis() - DateUtils.DAY_IN_MILLIS;
        int recent = 0;
        lastId = null;
        for (Account a : all) {
            if (a.lastOpened > newest) { newest = a.lastOpened; lastId = a.id; }
            if (a.lastOpened > today) recent++;
            if ((group.isEmpty() || a.group.equals(group)) && a.name.toLowerCase(Locale.ROOT).contains(q)) shown.add(a);
        }
        stats.setText(String.format(new Locale("bn"), "%dটা account · আজ খোলা %dটা", all.size(), recent));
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
            (name, g) -> openId(store.add(name, Store.MUSE, true, g).id));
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

    private interface Saved { void run(String name, String group); }

    private void form(String title, String name, String g, Saved done) {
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
        box.addView(n);
        box.addView(s, new LinearLayout.LayoutParams(-1, dp(52)));
        new AlertDialog.Builder(this).setTitle(title).setView(box).setNegativeButton("বাতিল", null)
            .setPositiveButton("সেভ", (d, w) -> {
                String v = n.getText().toString().trim();
                if (v.isEmpty()) { toast("নাম দিন"); return; }
                done.run(v, s.getSelectedItemPosition() == 0 ? "" : options[s.getSelectedItemPosition()]);
            }).show();
    }

    private void menu(Account a) {
        new AlertDialog.Builder(this).setTitle(a.name)
            .setItems(new String[] {"নাম ও group বদলান", a.remindAt == 0 ? "Reminder দিন" : "Reminder বাতিল করুন",
                "মুছে ফেলুন", "Home screen-এ icon বসান"}, (d, which) -> {
                if (which == 0) form("বদলান", a.name, a.group, (name, g) -> {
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
        String[] themes = {"ফোনের মতো", "Light", "Dark"};
        m.getMenu().add(0, 0, 0, "Theme: " + themes[settings().getInt("theme", 0)]);
        m.getMenu().add(0, 3, 3, "অন্য site যোগ করুন");
        m.getMenu().add(0, 1, 1, "Backup file বানান");
        m.getMenu().add(0, 2, 2, "Backup থেকে ফেরান");
        m.setOnMenuItemClickListener(i -> {
            if (i.getItemId() == 0) {
                new AlertDialog.Builder(this).setTitle("Theme").setItems(themes, (d, w) -> {
                    settings().edit().putInt("theme", w).apply();
                    recreate();
                }).show();
            } else if (i.getItemId() == 3) addSite();
            else if (i.getItemId() == 1) {
                new AlertDialog.Builder(this).setTitle("Backup")
                    .setMessage("Account-এর নাম, site, group আর আপনার prompt file-এ থাকবে। Login আর password থাকবে না।")
                    .setNegativeButton("বাতিল", null)
                    .setPositiveButton("বানান", (d, w) -> pickFile(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
                        .putExtra(Intent.EXTRA_TITLE, "multimuse-backup.json"), REQ_EXPORT)).show();
            } else pickFile(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), REQ_IMPORT);
            return true;
        });
        m.show();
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
                try (OutputStream out = getContentResolver().openOutputStream(file, "wt")) {
                    out.write(store.exportJson().getBytes(StandardCharsets.UTF_8));
                }
                toast("Backup হয়েছে");
            } else {
                ByteArrayOutputStream buf = new ByteArrayOutputStream();
                try (InputStream in = getContentResolver().openInputStream(file)) {
                    byte[] b = new byte[8192];
                    for (int n; (n = in.read(b)) > 0; ) {
                        buf.write(b, 0, n);
                        if (buf.size() > 5_000_000) throw new IOException("Too large");
                    }
                }
                int[] added = store.importJson(new String(buf.toByteArray(), StandardCharsets.UTF_8));
                all = store.load();
                refresh();
                toast(added[0] + "টা account, " + added[1] + "টা prompt যোগ হয়েছে। Login আবার করতে হবে।");
            }
        } catch (IOException | JSONException e) {
            toast(req == REQ_EXPORT ? "Backup হয়নি" : "এটা এই app-এর backup file নয়");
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
            LinearLayout outer = new LinearLayout(MainActivity.this);
            outer.setPadding(dp(12), dp(4), dp(12), dp(4));
            LinearLayout row = new LinearLayout(MainActivity.this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), 0, dp(10));
            row.setBackground(box(card, last ? strong : 0, 18));
            TextView badge = label("", 17, 0xFFFFFFFF);
            paintBadge(badge, a);
            row.addView(badge, new LinearLayout.LayoutParams(dp(46), dp(46)));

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
