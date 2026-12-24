package com.arafat.multimuse;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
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
                out.add(new Account(o.getString("id"), o.getString("name"), o.getString("url")));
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
                a.put(new JSONObject().put("id", x.id).put("name", x.name).put("url", x.url));
            }
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        prefs.edit().putString("list", a.toString()).apply();
    }

    Set<String> pendingDeletes() { return new HashSet<>(prefs.getStringSet("pending", new HashSet<>())); }

    void setPendingDeletes(Set<String> s) { prefs.edit().putStringSet("pending", s).apply(); }
}
