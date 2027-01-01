package com.arafat.multimuse;

import android.net.Uri;
import android.webkit.CookieManager;
import androidx.webkit.CookieManagerCompat;
import androidx.webkit.Profile;
import androidx.webkit.ProfileStore;
import androidx.webkit.WebViewFeature;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Everything needed to go on with another phone: accounts, prompts, logins and saved passwords.
 * The file opens every account, so it is always locked with the person's own password.
 */
final class Backup {
    private static final byte[] MARK = "MMB1".getBytes(StandardCharsets.US_ASCII);
    private static final int ROUNDS = 310_000;
    /** Sites that take part in a Muse login. */
    private static final String[] LOGIN_SITES = {"muse.ai", "www.muse.ai", "auth.muse.ai", "meta.com", "www.meta.com",
        "auth.meta.com", "accounts.meta.com", "facebook.com", "www.facebook.com", "m.facebook.com", "www.instagram.com"};

    private Backup() {}

    /** Reads all there is to save. Must run on the main thread, like everything about cookies. */
    static String collect(Store store, Vault vault) throws JSONException {
        JSONArray tabs = new JSONArray();
        for (Account a : store.load()) {
            JSONObject o = Store.toJson(a);
            o.remove("remind");
            Map<String, String[]> saved = vault.all(a.id);
            JSONObject logins = new JSONObject();
            for (Map.Entry<String, String[]> e : saved.entrySet()) {
                logins.put(e.getKey(), new JSONArray(Arrays.asList(e.getValue())));
            }
            tabs.put(o.put("logins", logins).put("cookies", cookies(a, saved.keySet())));
        }
        return new JSONObject().put("multimuse", 2).put("tabs", tabs)
            .put("prompts", Store.promptJson(store.prompts())).toString();
    }

    private static JSONArray cookies(Account a, Set<String> savedSites) throws JSONException {
        JSONArray out = new JSONArray();
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
            || !WebViewFeature.isFeatureSupported(WebViewFeature.GET_COOKIE_INFO)) return out;
        Profile p = ProfileStore.getInstance().getProfile(a.profile());
        if (p == null) return out; // never opened
        CookieManager cm = p.getCookieManager();
        Set<String> roots = new LinkedHashSet<>();
        for (String s : new String[] {a.home, a.url}) {
            Uri u = Uri.parse(s);
            if (u.getAuthority() != null) roots.add(u.getScheme() + "://" + u.getAuthority());
        }
        for (String s : LOGIN_SITES) roots.add("https://" + s);
        for (String s : savedSites) if (!s.isEmpty()) roots.add("https://" + s);
        Map<String, JSONArray> found = new LinkedHashMap<>();
        for (String root : roots) {
            for (String path : new String[] {"/", "/api/"}) {
                for (String c : CookieManagerCompat.getCookieInfo(cm, root + path)) {
                    String name = c.split("=", 2)[0].trim(), low = c.toLowerCase(Locale.ROOT);
                    int d = low.indexOf("; domain=");
                    String where = d < 0 ? root : low.substring(d + 9).split(";", 2)[0].trim();
                    int at = low.indexOf("; path=");
                    String dir = at < 0 ? "/" : c.substring(at + 7).split(";", 2)[0].trim();
                    found.putIfAbsent(name + "|" + where + "|" + dir, new JSONArray().put(root + path).put(c));
                }
            }
        }
        for (JSONArray c : found.values()) out.put(c);
        return out;
    }

    static boolean isLocked(byte[] file) {
        return file.length > 32 + MARK.length && Arrays.equals(Arrays.copyOf(file, MARK.length), MARK);
    }

    /** Slow on purpose, so that guessing the password takes long. Not for the main thread. */
    static byte[] lock(String text, String password) throws GeneralSecurityException {
        byte[] salt = new byte[16], iv = new byte[12];
        SecureRandom random = new SecureRandom();
        random.nextBytes(salt);
        random.nextBytes(iv);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key(password, salt), new GCMParameterSpec(128, iv));
        byte[] body = c.doFinal(text.getBytes(StandardCharsets.UTF_8));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : new byte[][] {MARK, salt, iv, body}) out.write(part, 0, part.length);
        return out.toByteArray();
    }

    /** Fails when the password is wrong or the file was changed. */
    static String unlock(byte[] f, String password) throws GeneralSecurityException {
        int at = MARK.length;
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key(password, Arrays.copyOfRange(f, at, at + 16)),
            new GCMParameterSpec(128, Arrays.copyOfRange(f, at + 16, at + 28)));
        return new String(c.doFinal(f, at + 28, f.length - at - 28), StandardCharsets.UTF_8);
    }

    private static SecretKeySpec key(String password, byte[] salt) throws GeneralSecurityException {
        return new SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(new PBEKeySpec(password.toCharArray(), salt, ROUNDS, 256)).getEncoded(), "AES");
    }

    /** Puts a backup into this phone. An account that is already here stays as it is. Returns {added, skipped}. */
    static int[] restore(String text, Store store, Vault vault) throws JSONException, GeneralSecurityException {
        JSONObject o = new JSONObject(text);
        if (o.optInt("multimuse") != 2) throw new JSONException("Not a backup of this app");
        JSONArray tabs = o.getJSONArray("tabs");
        List<Account> all = store.load();
        Set<String> pending = store.pendingDeletes();
        int added = 0;
        for (int i = 0; i < tabs.length(); i++) {
            JSONObject t = tabs.getJSONObject(i);
            Account a = Store.fromJson(t);
            if (!a.id.matches("[0-9a-fA-F-]{36}") || !a.url.matches("https?://.*")) throw new JSONException("Bad account");
            if (store.find(all, a.id) != null) continue;
            all.add(a);
            added++;
            pending.remove(a.profile()); // deleted here earlier, wanted again now
            JSONObject logins = t.getJSONObject("logins");
            for (java.util.Iterator<String> it = logins.keys(); it.hasNext(); ) {
                String site = it.next();
                JSONArray l = logins.getJSONArray(site);
                vault.put(site.isEmpty() ? a.id : a.id + "|" + site, l.getString(0), l.getString(1));
            }
            JSONArray cookies = t.getJSONArray("cookies");
            if (cookies.length() == 0 || !WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) continue;
            CookieManager cm = ProfileStore.getInstance().getOrCreateProfile(a.profile()).getCookieManager();
            for (int k = 0; k < cookies.length(); k++) {
                cm.setCookie(cookies.getJSONArray(k).getString(0), cookies.getJSONArray(k).getString(1));
            }
            cm.flush();
        }
        store.setPendingDeletes(pending);
        store.save(all);
        store.addPrompts(o.getJSONArray("prompts"));
        return new int[] {added, tabs.length() - added};
    }
}
