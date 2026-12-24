package com.arafat.multimuse;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Saves the account list, and the profiles still waiting to be erased. */
class Store {
    private final SharedPreferences prefs;

    Store(Context c) { prefs = c.getSharedPreferences("accounts", Context.MODE_PRIVATE); }

    List<Account> load() {
        List<Account> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs.getString("list", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                out.add(new Account(o.getString("id"), o.getString("name"), o.getString("url"),
                    o.optBoolean("named", true),
                    // Tabs from before PC mode stay as they were: a changed device can end a login.
                    o.optBoolean("pc", false)));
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
                    .put("named", x.named).put("pc", x.pc));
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

    /** Adds a tab with a fresh, empty profile and returns its id. */
    String newTab() {
        List<Account> all = load();
        Account a = new Account(UUID.randomUUID().toString(), "নতুন ট্যাব", "https://www.google.com", false, true);
        all.add(a);
        save(all);
        return a.id;
    }

    Set<String> pendingDeletes() { return new HashSet<>(prefs.getStringSet("pending", new HashSet<>())); }

    void setPendingDeletes(Set<String> s) { prefs.edit().putStringSet("pending", s).apply(); }
}
