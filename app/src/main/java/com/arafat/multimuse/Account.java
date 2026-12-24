package com.arafat.multimuse;

/** One saved tab. Its logins live in its own browser profile, shared with no other tab. */
class Account {
    final String id;
    String name;
    String url;
    /** True once the person has named the tab; until then it follows the page title. */
    boolean named;
    /** True when sites are asked for their computer version in this tab. */
    boolean pc;

    Account(String id, String name, String url, boolean named, boolean pc) {
        this.id = id; this.name = name; this.url = url; this.named = named; this.pc = pc;
    }

    String profile() { return "acc_" + id; }
}
