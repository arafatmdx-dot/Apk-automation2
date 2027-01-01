package com.arafat.multimuse;

/** One saved tab. Its logins live in its own browser profile, shared with no other tab. */
class Account {
    final String id;
    String name;
    String url;
    /** True once the person has named the tab; until then it follows the page title. */
    boolean named = true;
    /** True when sites are asked for their computer version in this tab. */
    boolean pc = false;
    /** True to lay pages out at a computer's width instead of fitting them to the phone. */
    boolean wide = false;
    /** The account's own first page, or empty for the front page of its last site. */
    String home = "";
    String group = "";
    /** The badge's colour, or 0 for one picked from the id. */
    int color = 0;
    /** A letter or emoji for the badge, or empty for one taken from the name. */
    String icon = "";
    long lastOpened = 0;
    int opens = 0;
    /** When to remind the person about this tab, or 0. */
    long remindAt = 0;

    Account(String id, String name, String url) { this.id = id; this.name = name; this.url = url; }

    String profile() { return "acc_" + id; }
}
