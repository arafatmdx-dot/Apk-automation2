package com.arafat.multimuse;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Saves the tab list, the prompts, and the profiles still waiting to be erased. */
class Store {
    static final String[] GROUPS = {"কাজ", "ব্যক্তিগত", "অন্যান্য"};
    static final String MUSE = "https://muse.ai";

    private final SharedPreferences prefs;
    final SharedPreferences status;

    Store(Context c) {
        prefs = c.getSharedPreferences("accounts", Context.MODE_PRIVATE);
        status = c.getSharedPreferences("status", Context.MODE_PRIVATE);
    }

    List<Account> load() {
        List<Account> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs.getString("list", "[]"));
            for (int i = 0; i < a.length(); i++) out.add(fromJson(a.getJSONObject(i)));
        } catch (JSONException e) {
            throw new IllegalStateException("Account list is damaged", e);
        }
        return out;
    }

    static Account fromJson(JSONObject o) throws JSONException {
        Account x = new Account(o.getString("id"), o.getString("name"), o.getString("url"));
        x.named = o.optBoolean("named", true);
        // Tabs from before PC mode stay as they were: a changed device can end a login.
        x.pc = o.optBoolean("pc", false);
        x.wide = o.optBoolean("wide", false);
        x.home = o.optString("home", "");
        if (x.home.isEmpty()) x.home = guessHome(x);
        x.group = o.optString("group", "");
        x.color = o.optInt("color", 0);
        x.icon = o.optString("icon", "");
        x.lastOpened = o.optLong("last", 0);
        x.opens = o.optInt("opens", 0);
        x.remindAt = o.optLong("remind", 0);
        return x;
    }

    /** Accounts from before 0.7 have no first page saved. Muse and the sites of its login mean Muse. */
    private static String guessHome(Account x) {
        Uri u = Uri.parse(x.url);
        String host = u.getHost();
        if (host == null || x.name.matches("Muse \\d+")) return MUSE;
        for (String s : new String[] {"muse.ai", "meta.com", "facebook.com", "instagram.com"}) {
            if (host.equals(s) || host.endsWith("." + s)) return MUSE;
        }
        return u.getScheme() + "://" + u.getAuthority();
    }

    static JSONObject toJson(Account x) throws JSONException {
        return new JSONObject().put("id", x.id).put("name", x.name).put("url", x.url)
            .put("named", x.named).put("pc", x.pc).put("group", x.group).put("wide", x.wide).put("home", x.home)
            .put("color", x.color).put("icon", x.icon)
            .put("last", x.lastOpened).put("opens", x.opens).put("remind", x.remindAt);
    }

    void save(List<Account> list) {
        JSONArray a = new JSONArray();
        try {
            for (Account x : list) a.put(toJson(x));
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        prefs.edit().putString("list", a.toString()).apply();
    }

    // ---- what running pages report. Kept apart from the list, so that neither overwrites the other.

    boolean unread(String id) { return status.getBoolean("new_" + id, false); }

    void setUnread(String id, boolean on) {
        if (unread(id) != on) status.edit().putBoolean("new_" + id, on).apply();
    }

    /** How much of the weekly limit is left, or -1 when the page has not shown it yet. */
    int left(String id) { return status.getInt("left_" + id, -1); }
    String reset(String id) { return status.getString("reset_" + id, ""); }
    long leftSeen(String id) { return status.getLong("seen_" + id, 0); }

    void setLeft(String id, int left, String reset) {
        if (left(id) == left && System.currentTimeMillis() - leftSeen(id) < 60_000) return;
        status.edit().putInt("left_" + id, left).putString("reset_" + id, reset)
            .putLong("seen_" + id, System.currentTimeMillis()).apply();
    }

    void forget(String id) {
        status.edit().remove("new_" + id).remove("left_" + id).remove("reset_" + id).remove("seen_" + id).apply();
    }

    Account find(List<Account> list, String id) {
        for (Account a : list) if (a.id.equals(id)) return a;
        return null;
    }

    Account add(String name, String url, boolean named, String group) {
        List<Account> all = load();
        Account a = new Account(UUID.randomUUID().toString(), name, url);
        a.named = named;
        a.pc = true;
        a.home = url;
        a.group = group;
        all.add(a);
        save(all);
        return a;
    }

    void opened(String id) {
        List<Account> all = load();
        Account a = find(all, id);
        if (a == null) return;
        a.lastOpened = System.currentTimeMillis();
        a.opens++;
        save(all);
    }

    Set<String> pendingDeletes() { return new HashSet<>(prefs.getStringSet("pending", new HashSet<>())); }

    void setPendingDeletes(Set<String> s) { prefs.edit().putStringSet("pending", s).apply(); }

    // ---- prompts: each is {title, text}

    List<String[]> prompts() {
        List<String[]> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs.getString("prompts", "[]"));
            for (int i = 0; i < a.length(); i++) {
                out.add(new String[] {a.getJSONObject(i).getString("t"), a.getJSONObject(i).getString("p")});
            }
        } catch (JSONException e) {
            throw new IllegalStateException("Prompt list is damaged", e);
        }
        return out;
    }

    void savePrompts(List<String[]> list) { prefs.edit().putString("prompts", promptJson(list).toString()).apply(); }

    static JSONArray promptJson(List<String[]> list) {
        JSONArray a = new JSONArray();
        try {
            for (String[] p : list) a.put(new JSONObject().put("t", p[0]).put("p", p[1]));
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        return a;
    }

    // ---- backup files from before 0.8: names, sites and prompts only

    /** Adds what the file holds beside what is already here. Returns {tabs, prompts} added. */
    int[] importJson(String text) throws JSONException {
        JSONObject o = new JSONObject(text);
        if (o.optInt("multimuse") != 1) throw new JSONException("Not a backup of this app");
        List<Account> all = load();
        JSONArray tabs = o.getJSONArray("tabs");
        for (int i = 0; i < tabs.length(); i++) {
            JSONObject t = tabs.getJSONObject(i);
            String url = t.getString("url");
            if (!url.startsWith("https://") && !url.startsWith("http://")) throw new JSONException("Bad address");
            Account a = new Account(UUID.randomUUID().toString(), t.getString("name"), url);
            a.named = t.optBoolean("named", true);
            a.pc = t.optBoolean("pc", true);
            a.home = url;
            a.group = t.optString("group", "");
            all.add(a);
        }
        save(all);
        return new int[] {tabs.length(), addPrompts(o.getJSONArray("prompts"))};
    }

    /** Adds the prompts that are not here yet. Returns how many. */
    int addPrompts(JSONArray ps) throws JSONException {
        List<String[]> mine = prompts();
        int added = 0;
        for (int i = 0; i < ps.length(); i++) {
            String[] p = {ps.getJSONObject(i).getString("t"), ps.getJSONObject(i).getString("p")};
            boolean have = false;
            for (String[] m : mine) have |= m[0].equals(p[0]) && m[1].equals(p[1]);
            if (!have) { mine.add(p); added++; }
        }
        savePrompts(mine);
        return added;
    }
}
