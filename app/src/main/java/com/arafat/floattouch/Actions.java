package com.arafat.floattouch;

import java.util.Arrays;

public class Actions {
    public static final String[] ALL = {
            "NONE", "MENU", "BACK", "HOME", "RECENTS", "NOTIFICATIONS", "QUICK_SETTINGS",
            "SCREENSHOT", "LOCK", "POWER", "VOL_UP", "VOL_DOWN", "SILENT", "FLASHLIGHT",
            "ROTATION", "BRIGHT_UP", "BRIGHT_DOWN", "WIFI", "BLUETOOTH", "APPS", "SETTINGS"
    };

    /** Items that can be placed inside the menu (everything except NONE and MENU). */
    public static String[] menuChoices() {
        return Arrays.copyOfRange(ALL, 2, ALL.length);
    }

    public static String label(String id) {
        switch (id) {
            case "NONE": return "কিছু না";
            case "MENU": return "মেনু খুলুন";
            case "BACK": return "ব্যাক";
            case "HOME": return "হোম";
            case "RECENTS": return "সাম্প্রতিক";
            case "NOTIFICATIONS": return "নোটিফিকেশন";
            case "QUICK_SETTINGS": return "কুইক সেটিংস";
            case "SCREENSHOT": return "স্ক্রিনশট";
            case "LOCK": return "স্ক্রিন লক";
            case "POWER": return "পাওয়ার মেনু";
            case "VOL_UP": return "ভলিউম +";
            case "VOL_DOWN": return "ভলিউম −";
            case "SILENT": return "সাইলেন্ট";
            case "FLASHLIGHT": return "টর্চ";
            case "ROTATION": return "অটো-রোটেট";
            case "BRIGHT_UP": return "আলো +";
            case "BRIGHT_DOWN": return "আলো −";
            case "WIFI": return "Wi-Fi";
            case "BLUETOOTH": return "Bluetooth";
            case "APPS": return "প্রিয় অ্যাপ";
            case "SETTINGS": return "সেটিংস";
        }
        return id;
    }

    public static String icon(String id) {
        switch (id) {
            case "NONE": return "🚫";
            case "MENU": return "🔘";
            case "BACK": return "⬅️";
            case "HOME": return "🏠";
            case "RECENTS": return "🗂️";
            case "NOTIFICATIONS": return "🔔";
            case "QUICK_SETTINGS": return "🎛️";
            case "SCREENSHOT": return "📸";
            case "LOCK": return "🔒";
            case "POWER": return "⚡";
            case "VOL_UP": return "🔊";
            case "VOL_DOWN": return "🔉";
            case "SILENT": return "🔕";
            case "FLASHLIGHT": return "🔦";
            case "ROTATION": return "🔄";
            case "BRIGHT_UP": return "🔆";
            case "BRIGHT_DOWN": return "🔅";
            case "WIFI": return "📶";
            case "BLUETOOTH": return "🔵";
            case "APPS": return "⭐";
            case "SETTINGS": return "⚙️";
        }
        return "•";
    }

    public static String full(String id) {
        return icon(id) + "  " + label(id);
    }
}
