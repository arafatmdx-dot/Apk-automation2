package com.arafat.multimuse;

/** One saved person. Passwords are never stored: the web session keeps the login. */
class Account {
    final String id;
    String name;
    String url;

    Account(String id, String name, String url) { this.id = id; this.name = name; this.url = url; }

    /** Name of the isolated browser profile holding this account's cookies and storage. */
    String profile() { return "acc_" + id; }
}
