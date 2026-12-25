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
    String group = "";
    long lastOpened = 0;
    int opens = 0;
    /** When to remind the person about this tab, or 0. */
    long remindAt = 0;

    Account(String id, String name, String url) { this.id = id; this.name = name; this.url = url; }

    String profile() { return "acc_" + id; }
}
