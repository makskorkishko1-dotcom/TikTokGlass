// SPDX-License-Identifier: GPL-3.0-only
// TikTokGlass original narrow local filter implementation.
// Hook contract: HushFeed https://github.com/SysAdminDoc/HushFeed
// pinned 49ddc4d07216738af8d2cd9c5ec9ad24bba26d59
// FeedFilterPatch.kt main FeedApiService.fetchFeedList response only.
// Its broader filtering, telemetry, ad, caption-fetching and other hooks are not reused.
package app.tiktokglass.extension;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** Only called by the reviewed main feed response hook, never from shared getters. */
public final class FeedFilter {
    private static final String LIST_MODEL = "com.ss.android.ugc.aweme.feed.model.FeedItemList";
    private static final String ITEM_MODEL = "com.ss.android.ugc.aweme.feed.model.Aweme";
    private static final int MAX_BATCH = 512;
    private FeedFilter() {}

    private static final class RuleHolder {
        static final LocalFeedRules RULES = LocalFeedRules.from(
                GlassSettings.promoPresetEnabled(), GlassSettings.blockedWords(), GlassSettings.blockedCreators());
    }

    /**
     * Patch entry point. Changes only the local response's public items field after a complete
     * successful review. No profile/search/following/DM getters, account, engagement or server
     * requests are touched. Fail open for unexpected platform model layouts or runtime errors.
     */
    public static void filter(Object response) {
        try {
            if (!GlassSettings.filterEnabled()) return;
            filterWithRules(response, RuleHolder.RULES);
        } catch (Exception | LinkageError ignored) {
            // Keep original list; no exception, diagnostic, or model contents leave this hook.
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void filterWithRules(Object response, LocalFeedRules rules) throws Exception {
        if (!rules.active() || response == null || !LIST_MODEL.equals(response.getClass().getName())) return;
        Field itemsField = response.getClass().getField("items");
        Field profileField = response.getClass().getField("dataUserId");
        Object user = profileField.get(response);
        if (user != null && (!(user instanceof String) || !((String) user).isEmpty())) return;
        Object rawItems = itemsField.get(response);
        if (!(rawItems instanceof List)) return;
        List items = (List) rawItems;
        int size = items.size();
        if (size < 2 || size > MAX_BATCH) return;

        // Preserve the original first item as a conservative opening/position anchor, and never
        // replace an all-matching response with an empty or single-item list. Unknown rows stay.
        ArrayList kept = new ArrayList(size);
        int matches = 0;
        for (int i = 0; i < size; i++) {
            Object item = items.get(i);
            boolean matched = matches(item, rules);
            if (matched) matches++;
            if (i == 0 || !matched) kept.add(item);
        }
        if (matches == size || kept.size() == size || kept.isEmpty()) return;
        // Do not overwrite a response replaced by the host while we were reading.
        if (itemsField.get(response) != rawItems || items.size() != size) return;
        itemsField.set(response, kept);
    }

    private static Object invoke(Object owner, String name) throws Exception {
        if (owner == null) return null;
        Method method = owner.getClass().getMethod(name);
        return method.invoke(owner);
    }

    // Upstream's public model contract has both forms. Only use this exact public-field
    // fallback when the named public getter does not exist; a throwing getter is not bypassed.
    private static Object visibleProperty(Object owner, String getter, String field) throws Exception {
        if (owner == null) return null;
        try {
            return invoke(owner, getter);
        } catch (NoSuchMethodException missing) {
            return owner.getClass().getField(field).get(owner);
        }
    }

    private static boolean matches(Object item, LocalFeedRules rules) {
        if (item == null || !ITEM_MODEL.equals(item.getClass().getName())) return false;
        try {
            // Preserve the app's own ad payloads, even if the user's words match their captions.
            // The ordinary user-content filter does not change ad delivery.
            Object ad = invoke(item, "isAd");
            Object soft = invoke(item, "isSoftAd");
            if (!Boolean.FALSE.equals(ad) || !Boolean.FALSE.equals(soft)) return false;
            Object text = invoke(item, "getDesc");
            if (text != null && !(text instanceof String)) return false;
            String creator = null;
            if (rules.hasCreatorRules()) {
                try {
                    Object author = visibleProperty(item, "getAuthor", "author");
                    Object handle = visibleProperty(author, "getUniqueId", "uniqueId");
                    if (handle instanceof String) creator = (String) handle;
                } catch (Exception | LinkageError ignored) {
                    // Creator information unavailable: no guess from unseen UID or display name.
                }
            }
            return rules.matches((String) text, creator);
        } catch (Exception | LinkageError ignored) {
            return false;
        }
    }
}
