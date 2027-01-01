package com.arafat.multimuse;

import android.content.ContentValues;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.MimeTypeMap;
import android.webkit.WebView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Saves a file that a page made by itself. There is no address to download, so it is copied out in parts. */
final class PageFile {
    private static final int PART = 768 * 1024;
    private final BaseActivity app;
    private final WebView page;
    private final String url;
    private final Handler clock = new Handler(Looper.getMainLooper());
    private OutputStream out;
    private Uri saved;
    private long size;

    private PageFile(BaseActivity app, WebView page, String url) { this.app = app; this.page = page; this.url = url; }

    static void save(BaseActivity app, WebView page, String url, String mime) {
        PageFile f = new PageFile(app, page, url);
        if (url.startsWith("data:")) { f.saveData(mime); return; }
        page.evaluateJavascript("window.__mmFiles?__mmFiles.info(" + JSONObject.quote(url) + "):null", r -> {
            try {
                JSONArray a = new JSONArray(r);
                f.size = a.getLong(0);
                f.open(a.getString(2), a.getString(1).isEmpty() ? mime : a.getString(1));
                app.toast("নামছে…");
                f.part(0);
            } catch (JSONException | IOException | RuntimeException e) { f.fail(); }
        });
    }

    private void saveData(String mime) {
        try {
            int comma = url.indexOf(',');
            String head = url.substring(5, comma), body = url.substring(comma + 1);
            byte[] b = head.endsWith(";base64") ? Base64.decode(Uri.decode(body), Base64.DEFAULT)
                : Uri.decode(body).getBytes(java.nio.charset.StandardCharsets.UTF_8);
            open("", head.split(";")[0].isEmpty() ? mime : head.split(";")[0]);
            out.write(b);
            done();
        } catch (IOException | RuntimeException e) { fail(); }
    }

    private void open(String name, String mime) throws IOException {
        String type = mime == null || mime.isEmpty() ? "application/octet-stream" : mime.split(";")[0].trim();
        String n = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
        if (n.length() > 120) n = n.substring(n.length() - 120);
        if (n.isEmpty() || n.startsWith(".")) {
            String ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(type);
            n = "muse-" + System.currentTimeMillis() + "." + (ext == null ? "bin" : ext);
        }
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues v = new ContentValues();
            v.put(MediaStore.Downloads.DISPLAY_NAME, n);
            v.put(MediaStore.Downloads.MIME_TYPE, type);
            v.put(MediaStore.Downloads.IS_PENDING, 1);
            saved = app.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (saved == null) throw new IOException("No place for the file");
            out = app.getContentResolver().openOutputStream(saved);
            if (out == null) throw new IOException("No place for the file");
        } else out = new FileOutputStream(new File(app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), n));
    }

    private void part(long from) {
        if (from >= size) {
            try { done(); } catch (IOException e) { fail(); }
            return;
        }
        page.evaluateJavascript("__mmFiles.read(" + JSONObject.quote(url) + "," + from + "," + PART + ")", r -> await(from, 0));
    }

    private void await(long from, int tries) {
        page.evaluateJavascript("window.__mmFiles?__mmFiles.out:'!'", r -> {
            try {
                if (r == null || r.equals("null")) {
                    if (tries > 300) { fail(); return; }
                    clock.postDelayed(() -> await(from, tries + 1), 50);
                    return;
                }
                String s = new JSONArray("[" + r + "]").getString(0);
                if (s.equals("!")) { fail(); return; }
                out.write(Base64.decode(s, Base64.DEFAULT));
                part(from + PART);
            } catch (JSONException | IOException | RuntimeException e) { fail(); }
        });
    }

    private void done() throws IOException {
        out.close();
        if (saved != null) {
            ContentValues v = new ContentValues();
            v.put(MediaStore.Downloads.IS_PENDING, 0);
            app.getContentResolver().update(saved, v, null, null);
        }
        app.toast("Download folder-এ সেভ হয়েছে");
    }

    private void fail() {
        try { if (out != null) out.close(); } catch (IOException e) { /* the part file goes next */ }
        if (saved != null) app.getContentResolver().delete(saved, null, null);
        app.toast("File নামানো যায়নি");
    }
}
