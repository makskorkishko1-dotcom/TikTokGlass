// SPDX-License-Identifier: GPL-3.0-only
// Original TikTokGlass implementation. HushFeed's public feedfilter feature informed the
// limited local-use scope; no upstream filter implementation or private service access is copied.
package app.tiktokglass.extension;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Immutable user-chosen literal caption words/phrases and exact creator handles. */
final class LocalFeedRules {
    private static final int MAX_LIST = 4096;
    private static final int MAX_RULES = 64;
    private static final int MAX_RULE = 96;
    private static final int MAX_CAPTION = 16384;
    private final List<String> phrases;
    private final Set<String> handles;

    private LocalFeedRules(List<String> phrases, Set<String> handles) {
        this.phrases = Collections.unmodifiableList(phrases);
        this.handles = Collections.unmodifiableSet(handles);
    }

    static LocalFeedRules from(boolean preset, String captionTerms, String creatorHandles) {
        LinkedHashSet<String> words = new LinkedHashSet<>();
        LinkedHashSet<String> users = new LinkedHashSet<>();
        if (preset) {
            words.add("ggsel");
            words.add("musordrop");
        }
        // Invalid/oversized input disables this filter rather than broadening a match.
        if (!load(captionTerms, words, false) || !load(creatorHandles, users, true)) {
            return new LocalFeedRules(new ArrayList<String>(), new LinkedHashSet<String>());
        }
        return new LocalFeedRules(new ArrayList<>(words), users);
    }

    boolean active() { return !phrases.isEmpty() || !handles.isEmpty(); }
    boolean hasCreatorRules() { return !handles.isEmpty(); }

    private static boolean load(String input, Set<String> output, boolean creator) {
        if (input == null || input.isEmpty()) return true;
        if (input.length() > MAX_LIST) return false;
        String[] entries = input.split("[\\r\\n,;]", -1);
        if (entries.length > MAX_RULES * 2) return false;
        for (String entry : entries) {
            String value = entry.trim();
            if (value.isEmpty()) continue;
            if (value.length() > MAX_RULE) return false;
            String normalized = creator ? handle(value) : words(value);
            if (normalized == null || normalized.isEmpty() || normalized.length() > MAX_RULE) return false;
            output.add(normalized);
            if (output.size() > MAX_RULES) return false;
        }
        return true;
    }

    // Punctuation (including hashtags, underscore, dots) separates caption words.
    // Unicode normalization handles fullwidth text, combining letters and locale-independent case.
    // No fuzzy matching, confusable guessing, stemming or user-defined regular expressions.
    private static String words(String value) {
        String folded = Normalizer.normalize(value, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        StringBuilder result = new StringBuilder(folded.length());
        for (int i = 0; i < folded.length();) {
            int cp = folded.codePointAt(i);
            i += Character.charCount(cp);
            int type = Character.getType(cp);
            if (Character.isLetterOrDigit(cp) || type == Character.NON_SPACING_MARK
                    || type == Character.COMBINING_SPACING_MARK || type == Character.ENCLOSING_MARK) {
                result.appendCodePoint(cp);
            } else if (result.length() > 0 && result.charAt(result.length() - 1) != ' ') {
                result.append(' ');
            }
        }
        return result.toString().trim();
    }

    private static String handle(String value) {
        String s = Normalizer.normalize(value.trim(), Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        if (s.startsWith("@")) s = s.substring(1);
        if (s.isEmpty() || s.length() > MAX_RULE) return null;
        for (int i = 0; i < s.length();) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            if (!Character.isLetterOrDigit(cp) && cp != '_' && cp != '.') return null;
        }
        return s;
    }

    boolean matches(String caption, String creatorHandle) {
        if (!handles.isEmpty() && creatorHandle != null && creatorHandle.length() <= MAX_RULE + 1) {
            String normalized = handle(creatorHandle);
            if (normalized != null && handles.contains(normalized)) return true;
        }
        if (phrases.isEmpty() || caption == null || caption.length() > MAX_CAPTION) return false;
        String text = " " + words(caption) + " ";
        for (String phrase : phrases) {
            // Surround with spaces so ggsel matches #GGSEL or ggsel.com, not ggselmania.
            if (text.contains(" " + phrase + " ")) return true;
        }
        return false;
    }
}
