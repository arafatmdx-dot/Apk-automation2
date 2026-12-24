package com.arafat.multimuse;

/** One saved tab. Its logins live in its own browser profile, shared with no other tab. */
class Account {
    final String id;
    String name;
    String url;
    /** True once the person has named the tab; until then it follows the page title. */
    boolean named;

    Account(String id, String name, String url, boolean named) {
        this.id = id; this.name = name; this.url = url; this.named = named;
    }

    String profile() { return "acc_" + id; }
}
