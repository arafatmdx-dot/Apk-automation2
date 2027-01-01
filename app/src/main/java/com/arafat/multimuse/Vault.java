package com.arafat.multimuse;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONException;
import org.json.JSONObject;

/** Saved logins, encrypted with a key that Android keeps and that never leaves this phone. */
class Vault {
    private static final String KEY = "multimuse_vault";
    private final SharedPreferences prefs;

    Vault(Context c) { prefs = c.getSharedPreferences("vault", Context.MODE_PRIVATE); }

    /** Every login saved in this tab, by site. The site is empty for one from version 0.2. */
    Map<String, String[]> all(String tab) {
        Map<String, String[]> out = new LinkedHashMap<>();
        for (String k : prefs.getAll().keySet()) {
            if (!k.equals(tab) && !k.startsWith(tab + "|")) continue;
            try { out.put(k.equals(tab) ? "" : k.substring(tab.length() + 1), get(k)); }
            catch (GeneralSecurityException e) { /* unreadable here as well, so there is nothing to save */ }
        }
        return out;
    }

    /** Forgets every password saved in this tab. */
    void removeTab(String tab) {
        SharedPreferences.Editor e = prefs.edit();
        for (String k : prefs.getAll().keySet()) if (k.equals(tab) || k.startsWith(tab + "|")) e.remove(k);
        e.apply();
    }

    void put(String id, String user, String pass) throws GeneralSecurityException {
        String json;
        try {
            json = new JSONObject().put("u", user).put("p", pass).toString();
        } catch (JSONException e) {
            throw new GeneralSecurityException(e);
        }
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key());
        byte[] body = c.doFinal(json.getBytes(StandardCharsets.UTF_8));
        prefs.edit().putString(id, b64(c.getIV()) + ":" + b64(body)).apply();
    }

    /** Returns {user, password}, or null when nothing is saved. */
    String[] get(String id) throws GeneralSecurityException {
        String raw = prefs.getString(id, null);
        if (raw == null) return null;
        String[] parts = raw.split(":");
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)));
        try {
            JSONObject o = new JSONObject(new String(
                c.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), StandardCharsets.UTF_8));
            return new String[] {o.getString("u"), o.getString("p")};
        } catch (JSONException e) {
            throw new GeneralSecurityException(e);
        }
    }

    private static String b64(byte[] b) { return Base64.encodeToString(b, Base64.NO_WRAP); }

    private static SecretKey key() throws GeneralSecurityException {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        try { ks.load(null); } catch (java.io.IOException e) { throw new GeneralSecurityException(e); }
        SecretKey k = (SecretKey) ks.getKey(KEY, null);
        if (k != null) return k;
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).build());
        return g.generateKey();
    }
}
