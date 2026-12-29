// SPDX-License-Identifier: GPL-3.0-only
// Synthetic fixture only. Not a production settings implementation.
package app.tiktokglass.extension;

public final class GlassSettings {
    static boolean enabled;
    static boolean preset;
    static String words = "";
    static String handles = "";
    public static boolean filterEnabled() { return enabled; }
    public static boolean promoPresetEnabled() { return preset; }
    public static String blockedWords() { return words; }
    public static String blockedCreators() { return handles; }
}
