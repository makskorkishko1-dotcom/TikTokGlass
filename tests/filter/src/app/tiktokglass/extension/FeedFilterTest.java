// SPDX-License-Identifier: GPL-3.0-only
package app.tiktokglass.extension;
import com.ss.android.ugc.aweme.feed.model.Aweme;
import com.ss.android.ugc.aweme.feed.model.FeedItemList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class FeedFilterTest {
    private static int checks;
    private static void check(boolean pass, String text) {
        checks++;
        if (!pass) throw new AssertionError(text);
    }
    private static Aweme item(String caption, String handle) {
        return new Aweme(caption, handle, false, false, false);
    }
    private static FeedItemList page(Object... items) {
        return new FeedItemList(new ArrayList<>(Arrays.asList(items)));
    }
    public static void main(String[] args) {
        LocalFeedRules none = LocalFeedRules.from(false, "", "");
        check(!none.active() && !none.matches("ggsel", "a"), "default inactive");
        LocalFeedRules preset = LocalFeedRules.from(true, "", "");
        check(preset.matches("Look #ＧＧＳＥＬ!", null), "NFKC and hashtag");
        check(preset.matches("GGSEL.COM", null), "domain punctuation");
        check(preset.matches("promo: MUSORDROP.", null), "case punctuation");
        check(!preset.matches("ggselmania musordrops not related", null), "no substring false positives");
        LocalFeedRules custom = LocalFeedRules.from(false, "hello world;КУПИ ТУТ", "@My.User\nOther_name");
        check(custom.matches("Hello, world!", null), "phrase punctuation");
        check(custom.matches("купИ тут", null), "Cyrillic case");
        check(custom.matches(null, "MY.USER"), "creator exact");
        check(custom.matches(null, "@OTHER_NAME"), "optional @");
        check(!custom.matches(null, "my.user2"), "creator no prefix");
        check(!custom.matches("my.user", "other"), "creator not searched in captions");
        check(!LocalFeedRules.from(true, "a".repeat(4097), "").active(), "oversize fail open");
        check(!LocalFeedRules.from(true, "", "not a handle").active(), "malformed handle fail open");
        check(!LocalFeedRules.from(true, ".*", "").active(), "not regex wildcard");
        check(!preset.matches("a".repeat(16385) + " ggsel", null), "overlong caption kept");

        Aweme anchor = item("#GGSEL", "ordinary");
        Aweme blockedCaption = item("advertorial MUSORDROP", "ordinary");
        Aweme blockedCreator = item("unrelated", "Bad.User");
        Aweme kept = item("nothing", "bad.user2");
        Aweme ad = new Aweme("ggsel", "bad.user", true, false, false);
        Aweme soft = new Aweme("ggsel", "bad.user", false, true, false);
        Aweme unsupported = new Aweme("ggsel", "bad.user", false, false, true);
        Object unknown = new Object();
        FeedItemList list = page(anchor, blockedCaption, blockedCreator, kept, ad, soft, unsupported, unknown, null);
        List<Object> original = list.items;
        FeedFilter.filter(list);
        check(list.items == original, "disabled no replacement");
        GlassSettings.enabled = true;
        GlassSettings.preset = true;
        GlassSettings.handles = "@bad.user";
        FeedFilter.filter(list);
        check(list.items != original, "only local list replaced");
        check(list.items.equals(Arrays.asList(anchor, kept, ad, soft, unsupported, unknown, null)), "first anchor, literal matches, paid markers, unknown rows preserved");
        check(original.size() == 9, "original input not mutated");
        check(list.hasMore == 1 && list.cursor == 12345L && list.requestId.equals("synthetic"), "other response metadata untouched");

        FeedItemList all = page(anchor, blockedCaption, blockedCreator);
        List<Object> before = all.items;
        FeedFilter.filter(all);
        check(all.items == before, "all-matching response left intact");
        FeedItemList prof = page(anchor, blockedCaption, kept);
        prof.dataUserId = "synthetic-profile";
        before = prof.items;
        FeedFilter.filter(prof);
        check(prof.items == before, "profile-stamped list left untouched");
        FeedItemList two = page(anchor, kept);
        before = two.items;
        FeedFilter.filter(two);
        check(two.items == before, "anchor-only match kept");
        FeedItemList empty = page();
        before = empty.items;
        FeedFilter.filter(empty);
        check(empty.items == before, "empty untouched");
        FeedItemList oversized = new FeedItemList(new ArrayList<>());
        for (int i = 0; i < 513; i++) oversized.items.add(blockedCaption);
        before = oversized.items;
        FeedFilter.filter(oversized);
        check(oversized.items == before, "oversized batch untouched");
        FeedFilter.filter(new Object());
        FeedFilter.filter(null);
        check(true, "unsupported/null inputs safe");
        GlassSettings.enabled = false;
        FeedItemList disabledAgain = page(anchor, blockedCaption, kept);
        before = disabledAgain.items;
        FeedFilter.filter(disabledAgain);
        check(disabledAgain.items == before, "disabled gate always checked");
        System.out.println("FeedFilter fixture: " + checks + " checks passed");
    }
}
