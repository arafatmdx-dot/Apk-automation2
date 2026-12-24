package com.arafat.multimuse;

import android.content.Context;
import android.webkit.WebSettings;
import android.webkit.WebView;
import androidx.webkit.UserAgentMetadata;
import androidx.webkit.WebSettingsCompat;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;
import java.util.Arrays;
import java.util.Collections;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Asks sites for their computer version: browser name, client hints, platform and page width. */
final class PcMode {
    /**
     * Runs before the page's own code. Phone sites ask for a phone-wide page through the
     * viewport tag, so that tag is held at a computer's width.
     */
    static final String SCRIPT =
        "(function(){"
        + "try{Object.defineProperty(Navigator.prototype,'platform',"
        + "{get:function(){return 'Win32';},configurable:true,enumerable:true});}catch(e){}"
        + "if(window!==window.top)return;"
        + "var W='width=1280';"
        + "function fix(){var m=document.querySelectorAll('meta[name=\"viewport\" i]');"
        + "for(var i=0;i<m.length;i++)if(m[i].getAttribute('content')!==W)m[i].setAttribute('content',W);"
        + "return m.length;}"
        + "new MutationObserver(fix).observe(document,"
        + "{childList:true,subtree:true,attributes:true,attributeFilter:['content']});"
        + "document.addEventListener('DOMContentLoaded',function(){"
        + "if(fix()||!document.head)return;var t=document.createElement('meta');"
        + "t.name='viewport';t.content=W;document.head.appendChild(t);});"
        + "})();";

    private PcMode() {}

    /** Returns false when this phone's WebView is too old to do all of it. */
    static boolean apply(Context c, WebView web) {
        // Keep the real engine version: a made-up one would break sites that check it.
        Matcher m = Pattern.compile("Chrome/((\\d+)[\\d.]*)").matcher(WebSettings.getDefaultUserAgent(c));
        boolean found = m.find();
        String full = found ? m.group(1) : "130.0.0.0";
        String major = found ? m.group(2) : "130";
        WebSettings s = web.getSettings();
        s.setUserAgentString("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/" + major + ".0.0.0 Safari/537.36");

        boolean complete = true;
        if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
            WebSettingsCompat.setUserAgentMetadata(s, new UserAgentMetadata.Builder()
                .setBrandVersionList(Arrays.asList(
                    brand("Chromium", major, full),
                    brand("Google Chrome", major, full),
                    brand("Not_A Brand", "24", "24.0.0.0")))
                .setFullVersion(full)
                .setPlatform("Windows")
                .setPlatformVersion("15.0.0")
                .setArchitecture("x86")
                .setBitness(64)
                .setModel("")
                .setMobile(false)
                .setWow64(false)
                .build());
        } else complete = false;
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(web, SCRIPT, Collections.singleton("*"));
        } else complete = false;
        return complete;
    }

    private static UserAgentMetadata.BrandVersion brand(String name, String major, String full) {
        return new UserAgentMetadata.BrandVersion.Builder()
            .setBrand(name).setMajorVersion(major).setFullVersion(full).build();
    }
}
