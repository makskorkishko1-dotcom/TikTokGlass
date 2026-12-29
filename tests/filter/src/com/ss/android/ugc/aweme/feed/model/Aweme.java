// SPDX-License-Identifier: GPL-3.0-only
// Original synthetic host model fixture, not TikTok's source/DEX.
package com.ss.android.ugc.aweme.feed.model;

public final class Aweme {
    private final String description;
    private final Author author;
    private final boolean ad, softAd, throwing;
    public Aweme(String description, String handle, boolean ad, boolean softAd, boolean throwing) {
        this.description = description;
        this.author = handle == null ? null : new Author(handle);
        this.ad = ad;
        this.softAd = softAd;
        this.throwing = throwing;
    }
    public boolean isAd() { return ad; }
    public boolean isSoftAd() { return softAd; }
    public String getDesc() {
        if (throwing) throw new IllegalStateException("synthetic unavailable caption");
        return description;
    }
    public Author getAuthor() { return author; }
    public static final class Author {
        private final String name;
        Author(String name) { this.name = name; }
        public String getUniqueId() { return name; }
    }
}
