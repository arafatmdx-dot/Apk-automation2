package com.arafat.multimuse;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.webkit.Profile;
import androidx.webkit.ProfileStore;
import androidx.webkit.WebViewFeature;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** The account list: tap to open, hold to edit or delete. */
public class MainActivity extends LockedActivity {
    private static final String DEFAULT_URL = "https://muse.ai";
    private static final int[] COLORS = {
        0xFF1F4E5F, 0xFFB5523B, 0xFF4F6D3A, 0xFF6B4E8E, 0xFFA8751A, 0xFF2F6DA8, 0xFF9C3D6B, 0xFF4A4A4A };

    private Store store;
    private Vault vault;
    private List<Account> all;
    private final List<Account> shown = new ArrayList<>();
    private String query = "";
    private TextView title;
    private final RowAdapter adapter = new RowAdapter();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        vault = new Vault(this);
        all = store.load();
        erasePending();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(COLORS[0]);
        bar.setPadding(dp(16), dp(8), dp(8), dp(8));
        title = new TextView(this);
        title.setTextColor(Color.WHITE);
        title.setTextSize(20);
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button add = new Button(this);
        add.setText("+ যোগ করুন");
        add.setOnClickListener(v -> edit(null));
        bar.addView(add);
        root.addView(bar);

        EditText search = new EditText(this);
        search.setHint("নাম দিয়ে খুঁজুন");
        search.setSingleLine(true);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            @Override public void onTextChanged(CharSequence s, int a, int c, int d) {}
            @Override public void afterTextChanged(Editable s) { query = s.toString(); refresh(); }
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.setMargins(dp(12), dp(8), dp(12), dp(4));
        root.addView(search, sp);

        ListView list = new ListView(this);
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> open(shown.get(pos)));
        list.setOnItemLongClickListener((p, v, pos, id) -> { menu(shown.get(pos)); return true; });
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        setContentView(root);
        refresh();
    }

    private void refresh() {
        shown.clear();
        String q = query.trim().toLowerCase(Locale.ROOT);
        for (Account a : all) if (a.name.toLowerCase(Locale.ROOT).contains(q)) shown.add(a);
        title.setText("Multi Muse (" + all.size() + ")");
        adapter.notifyDataSetChanged();
    }

    private void open(Account a) {
        startActivity(new Intent(this, BrowserActivity.class)
            .putExtra("id", a.id).putExtra("name", a.name).putExtra("url", a.url).putExtra("profile", a.profile()));
    }

    private void menu(Account a) {
        new AlertDialog.Builder(this).setTitle(a.name)
            .setItems(new String[] {"নাম, ঠিকানা বা password বদলান", "মুছে ফেলুন"}, (d, which) -> {
                if (which == 0) edit(a); else confirmDelete(a);
            }).show();
    }

    private void edit(Account existing) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        EditText name = new EditText(this);
        name.setHint("নাম");
        name.setSingleLine(true);
        EditText url = new EditText(this);
        url.setHint("ঠিকানা");
        url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        name.setText(existing == null ? "" : existing.name);
        url.setText(existing == null ? DEFAULT_URL : existing.url);
        box.addView(name);
        box.addView(url);
        boolean saved = existing != null && vault.has(existing.id);
        EditText user = new EditText(this);
        user.setHint(saved ? "Email (সেভ আছে, বদলাতে লিখুন)" : "Email (ঐচ্ছিক)");
        user.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText pass = new EditText(this);
        pass.setHint(saved ? "Password (সেভ আছে, বদলাতে লিখুন)" : "Password (ঐচ্ছিক)");
        pass.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        box.addView(user);
        box.addView(pass);
        new AlertDialog.Builder(this)
            .setTitle(existing == null ? "নতুন account" : "বদলান")
            .setView(box)
            .setNegativeButton("বাতিল", null)
            .setPositiveButton("সেভ", (d, w) -> {
                String n = name.getText().toString().trim();
                String u = url.getText().toString().trim();
                if (!u.contains("://")) u = "https://" + u;
                if (n.isEmpty() || !u.startsWith("https://") || u.length() < 12) {
                    toast("নাম আর সঠিক https ঠিকানা দিন");
                    return;
                }
                String id = existing == null ? UUID.randomUUID().toString() : existing.id;
                String newUser = user.getText().toString().trim();
                String newPass = pass.getText().toString();
                if (!newUser.isEmpty() || !newPass.isEmpty()) {
                    try {
                        String[] old = vault.get(id);
                        vault.put(id, newUser.isEmpty() && old != null ? old[0] : newUser,
                            newPass.isEmpty() && old != null ? old[1] : newPass);
                    } catch (GeneralSecurityException e) {
                        toast("Password সেভ হয়নি, আবার চেষ্টা করুন");
                    }
                }
                if (existing == null) all.add(new Account(id, n, u));
                else { existing.name = n; existing.url = u; }
                store.save(all);
                refresh();
            }).show();
    }

    private void confirmDelete(Account a) {
        new AlertDialog.Builder(this)
            .setTitle(a.name + " মুছবেন?")
            .setMessage("এই ফোন থেকে এর login ও সেভ করা password মুছে যাবে। আসল Muse account মুছবে না।")
            .setNegativeButton("না", null)
            .setPositiveButton("মুছুন", (d, w) -> {
                all.remove(a);
                vault.remove(a.id);
                store.save(all);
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

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private class RowAdapter extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int i) { return shown.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public View getView(int i, View old, ViewGroup parent) {
            LinearLayout row = (LinearLayout) old;
            if (row == null) {
                row = new LinearLayout(MainActivity.this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(16), dp(10), dp(16), dp(10));
                TextView badge = new TextView(MainActivity.this);
                badge.setGravity(Gravity.CENTER);
                badge.setTextColor(Color.WHITE);
                badge.setTextSize(18);
                row.addView(badge, new LinearLayout.LayoutParams(dp(44), dp(44)));
                TextView name = new TextView(MainActivity.this);
                name.setTextColor(0xFF222222);
                name.setTextSize(17);
                name.setPadding(dp(14), 0, 0, 0);
                row.addView(name);
            }
            Account a = shown.get(i);
            TextView badge = (TextView) row.getChildAt(0);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(COLORS[Math.floorMod(a.id.hashCode(), COLORS.length)]);
            badge.setBackground(circle);
            badge.setText(a.name.substring(0, a.name.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT));
            ((TextView) row.getChildAt(1)).setText(a.name);
            return row;
        }
    }
}
