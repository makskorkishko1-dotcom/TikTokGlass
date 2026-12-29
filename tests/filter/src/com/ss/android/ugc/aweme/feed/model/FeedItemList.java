// SPDX-License-Identifier: GPL-3.0-only
// Original synthetic host model fixture, not TikTok's source/DEX.
package com.ss.android.ugc.aweme.feed.model;
import java.util.List;

public final class FeedItemList {
    public List<Object> items;
    public String dataUserId;
    public int hasMore = 1;
    public long cursor = 12345L;
    public String requestId = "synthetic";
    public FeedItemList(List<Object> items) { this.items = items; }
}
