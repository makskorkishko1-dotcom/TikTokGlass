// SPDX-License-Identifier: GPL-3.0-only
// Alternative, original synthetic model with only public visible author/handle fields.
package com.ss.android.ugc.aweme.feed.model;

public final class Aweme {
    private final String description;
    public final Author author;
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
    public static final class Author {
        public final String uniqueId;
        Author(String name) { this.uniqueId = name; }
    }
}
