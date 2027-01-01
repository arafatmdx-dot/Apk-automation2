package com.arafat.multimuse;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Saved prompts. Opened from a tab it hands the chosen prompt back; otherwise it copies it. */
public class PromptsActivity extends BaseActivity {
    private static final String[][] READY = {
        {"🎬 Video: product reel", "Make a vertical 9:16 video, 8 seconds. Subject: [product]. Start on a close detail, pull back slowly to show it in use, soft daylight, natural colours, no text on screen."},
        {"🎬 Video: nature scene", "Vertical 9:16 video, 8 seconds. A quiet [place] at sunrise, light mist, camera gliding forward at walking pace, realistic sound of birds and water."},
        {"✍️ Facebook caption", "এই বিষয়ে একটা Facebook caption লেখো: [বিষয়]। প্রথম লাইনে আগ্রহ জাগাও, মোট ৪ লাইনের মধ্যে রাখো, শেষে একটা প্রশ্ন আর ৫টা hashtag দাও।"},
        {"📺 YouTube title ও description", "Video-র বিষয়: [বিষয়]। ৫টা title (৬০ অক্ষরের মধ্যে), একটা ৩ লাইনের description আর ১৫টা tag দাও।"},
        {"💡 Content idea", "[page-এর বিষয়] নিয়ে আগামী ৭ দিনের জন্য ৭টা reel idea দাও। প্রতিটার hook, মূল কথা আর শেষের call to action এক লাইন করে লেখো।"},
        {"📝 সহজ করে বোঝাও", "এই লেখাটা সহজ বাংলায় ৫টা point-এ বোঝাও, আর কোনো তথ্য নিশ্চিত না হলে সেটা বলে দাও:\n[লেখা]"},
    };

    private Store store;
    private List<String[]> mine;
    private final List<String[]> shown = new ArrayList<>();
    private int mineShown;
    private String query = "";
    private boolean pick;
    private final Rows rows = new Rows();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        mine = store.prompts();
        pick = getIntent().getBooleanExtra("pick", false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bg);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(20), dp(12), dp(16), dp(8));
        TextView big = label("Prompts", 26, text);
        big.setTypeface(Typeface.DEFAULT_BOLD);
        bar.addView(big,
            new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView add = label("＋ নতুন", 15, 0xFFFFFFFF);
        add.setGravity(Gravity.CENTER);
        add.setPadding(dp(16), 0, dp(16), 0);
        add.setBackground(box(ACCENT, 0, 20));
        add.setOnClickListener(v -> edit(null));
        bar.addView(add, new LinearLayout.LayoutParams(-2, dp(40)));
        root.addView(bar);

        EditText search = new EditText(this);
        search.setHint("Prompt খুঁজুন");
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
        sp.setMargins(dp(16), dp(4), dp(16), dp(6));
        root.addView(search, sp);
        TextView hint = label(pick ? "ট্যাপ করলে লেখার ঘরে বসবে" : "ট্যাপ করলে copy হবে", 13, sub);
        hint.setPadding(dp(16), dp(2), dp(16), dp(6));
        root.addView(hint);

        ListView list = new ListView(this);
        list.setDivider(null);
        list.setAdapter(rows);
        list.setOnItemClickListener((p, v, i, id) -> use(shown.get(i)));
        list.setOnItemLongClickListener((p, v, i, id) -> { menu(i); return true; });
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        refresh();
    }

    private void refresh() {
        shown.clear();
        String q = query.trim().toLowerCase(Locale.ROOT);
        for (String[] p : mine) if ((p[0] + p[1]).toLowerCase(Locale.ROOT).contains(q)) shown.add(p);
        mineShown = shown.size();
        for (String[] p : READY) if ((p[0] + p[1]).toLowerCase(Locale.ROOT).contains(q)) shown.add(p);
        rows.notifyDataSetChanged();
    }

    private void use(String[] p) {
        if (pick) {
            setResult(RESULT_OK, new Intent().putExtra("text", p[1]));
            finish();
        } else copy(p[1]);
    }

    private void copy(String s) {
        getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("prompt", s));
        toast("Copy হয়েছে");
    }

    private void menu(int i) {
        String[] p = shown.get(i);
        boolean own = i < mineShown;
        String[] items = own ? new String[] {"Copy", "অনেক account-এ পাঠান", "বদলান", "মুছুন"}
            : new String[] {"Copy", "অনেক account-এ পাঠান", "নিজের মতো বদলে সেভ করুন"};
        new AlertDialog.Builder(this).setTitle(p[0]).setItems(items, (d, w) -> {
            if (w == 0) copy(p[1]);
            else if (w == 1) sendToMany(p[1]);
            else if (!own) editFrom(null, p);
            else if (w == 2) edit(p);
            else new AlertDialog.Builder(this).setTitle("Prompt মুছবেন?").setMessage(p[0])
                .setNegativeButton("না", null)
                .setPositiveButton("মুছুন", (d2, w2) -> { mine.remove(p); store.savePrompts(mine); refresh(); }).show();
        }).show();
    }

    private void edit(String[] old) { editFrom(old, old == null ? new String[] {"", ""} : old); }

    private void editFrom(String[] old, String[] start) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        EditText title = new EditText(this);
        title.setHint("নাম");
        title.setSingleLine(true);
        title.setText(start[0]);
        EditText body = new EditText(this);
        body.setHint("Prompt লিখুন");
        body.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        body.setMinLines(4);
        body.setMaxLines(10);
        body.setGravity(Gravity.TOP);
        body.setText(start[1]);
        box.addView(title);
        box.addView(body);
        new AlertDialog.Builder(this).setTitle("Prompt").setView(box).setNegativeButton("বাতিল", null)
            .setPositiveButton("সেভ", (d, w) -> {
                String p = body.getText().toString().trim();
                String t = title.getText().toString().trim();
                if (p.isEmpty()) { toast("Prompt খালি, সেভ হয়নি"); return; }
                if (t.isEmpty()) t = p.length() > 30 ? p.substring(0, p.offsetByCodePoints(0, Math.min(30, p.codePointCount(0, p.length())))) : p;
                String[] now = {t, p};
                if (old == null) mine.add(0, now); else mine.set(mine.indexOf(old), now);
                store.savePrompts(mine);
                refresh();
            }).show();
    }

    private class Rows extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int i) { return shown.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public View getView(int i, View old, ViewGroup parent) {
            LinearLayout outer = new LinearLayout(PromptsActivity.this);
            outer.setPadding(dp(12), dp(4), dp(12), dp(4));
            LinearLayout row = new LinearLayout(PromptsActivity.this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(14), dp(10), dp(14), dp(10));
            row.setBackground(box(card, line, 12));
            row.addView(label(shown.get(i)[0] + (i < mineShown ? "" : "  · তৈরি"), 16, text));
            TextView body = label(shown.get(i)[1], 13, sub);
            body.setMaxLines(2);
            body.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(body);
            outer.addView(row, new LinearLayout.LayoutParams(-1, -2));
            return outer;
        }
    }
}
