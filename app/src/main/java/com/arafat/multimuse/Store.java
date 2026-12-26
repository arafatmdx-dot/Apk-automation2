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

    Store(Context c) { prefs = c.getSharedPreferences("accounts", Context.MODE_PRIVATE); }

    List<Account> load() {
        List<Account> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs.getString("list", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Account x = new Account(o.getString("id"), o.getString("name"), o.getString("url"));
                x.named = o.optBoolean("named", true);
                // Tabs from before PC mode stay as they were: a changed device can end a login.
                x.pc = o.optBoolean("pc", false);
                x.wide = o.optBoolean("wide", false);
                // Accounts from before 0.7 have no first page saved; the Muse ones go by their name.
                x.home = o.optString("home", x.name.matches("Muse \\d+") ? MUSE : "");
                x.group = o.optString("group", "");
                x.lastOpened = o.optLong("last", 0);
                x.opens = o.optInt("opens", 0);
                x.remindAt = o.optLong("remind", 0);
                out.add(x);
            }
        } catch (JSONException e) {
            throw new IllegalStateException("Account list is damaged", e);
        }
        return out;
    }

    void save(List<Account> list) {
        JSONArray a = new JSONArray();
        try {
            for (Account x : list) {
                a.put(new JSONObject().put("id", x.id).put("name", x.name).put("url", x.url)
                    .put("named", x.named).put("pc", x.pc).put("group", x.group)
                    .put("wide", x.wide).put("home", x.home)
                    .put("last", x.lastOpened).put("opens", x.opens).put("remind", x.remindAt));
            }
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        prefs.edit().putString("list", a.toString()).apply();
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

    private static JSONArray promptJson(List<String[]> list) {
        JSONArray a = new JSONArray();
        try {
            for (String[] p : list) a.put(new JSONObject().put("t", p[0]).put("p", p[1]));
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        return a;
    }

    // ---- backup: names, sites and prompts only, never logins or passwords

    String exportJson() throws JSONException {
        JSONArray tabs = new JSONArray();
        for (Account x : load()) {
            Uri u = Uri.parse(x.url);
            // Only the site: a full address can carry private codes.
            tabs.put(new JSONObject().put("name", x.name).put("url", u.getScheme() + "://" + u.getAuthority())
                .put("named", x.named).put("pc", x.pc).put("group", x.group));
        }
        return new JSONObject().put("multimuse", 1).put("tabs", tabs).put("prompts", promptJson(prompts())).toString(2);
    }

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
        List<String[]> mine = prompts();
        JSONArray ps = o.getJSONArray("prompts");
        int added = 0;
        for (int i = 0; i < ps.length(); i++) {
            String[] p = {ps.getJSONObject(i).getString("t"), ps.getJSONObject(i).getString("p")};
            boolean have = false;
            for (String[] m : mine) have |= m[0].equals(p[0]) && m[1].equals(p[1]);
            if (!have) { mine.add(p); added++; }
        }
        save(all);
        savePrompts(mine);
        return new int[] {tabs.length(), added};
    }
}
