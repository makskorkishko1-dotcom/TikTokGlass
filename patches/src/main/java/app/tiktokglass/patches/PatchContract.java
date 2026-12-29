// SPDX-License-Identifier: GPL-3.0-only
package app.tiktokglass.patches;

import java.nio.charset.StandardCharsets;
import java.util.Set;

/** Exact target and deterministic, bounded patch-time config. */
public final class PatchContract {
    private PatchContract() {}
    public static final String PACKAGE = "com.zhiliaoapp.musically";
    public static final String VERSION = "48.4.2";
    public static final long VERSION_CODE = 2024804020L;
    // Vendor signer reported by pinned HushFeed AppCompatibilities.kt.
    public static final String SIGNER = "9041803e91bcb814b4b4399fb5c85a91640b755e5e8ba76813814bf4cf2ab5ba";
    public static final String PREFIX = "assets/tiktokglass/";
    public static boolean exactTarget(String pkg, String version, String code, Set<String> signers) {
        return PACKAGE.equals(pkg) && VERSION.equals(version) && Long.toString(VERSION_CODE).equals(code)
                && signers != null && signers.equals(java.util.Collections.singleton(SIGNER));
    }
    public static int activityRegister(int count) {
        if (count < 2 || count > 65535) throw new IllegalArgumentException("Activity register bounds");
        return count - 2;
    }
    /** Reject any write that could reuse the original Activity receiver register. */
    public static boolean preservesReceiver(int count, int receiver, int destination, boolean wide) {
        if (count < 2 || count > 65535 || receiver != count - 2 || destination < 0
                || destination >= count || (wide && destination + 1 >= count)) return false;
        return destination != receiver && (!wide || destination + 1 != receiver);
    }
    public static int returnRegister(int count, int reg) {
        if (count < 1 || count > 65535 || reg < 0 || reg >= count || reg > 255)
            throw new IllegalArgumentException("Return register bounds");
        return reg;
    }
    public static byte[] settings(boolean glassEnabled, int opacityPercent, int likeSizePercent,
                                  int otherSizePercent, boolean filterEnabled, boolean promoPresetEnabled,
                                  String blockedWords, String blockedCreators) {
        if (opacityPercent < 20 || opacityPercent > 100 || likeSizePercent < 75 || likeSizePercent > 125
                || otherSizePercent < 75 || otherSizePercent > 125)
            throw new IllegalArgumentException("Visual option out of range");
        String data = "glassEnabled=" + glassEnabled + "\nopacityPercent=" + opacityPercent
                + "\nlikeSizePercent=" + likeSizePercent + "\notherSizePercent=" + otherSizePercent
                + "\nfilterEnabled=" + filterEnabled + "\npromoPresetEnabled=" + promoPresetEnabled
                + "\nblockedWords=" + encode(blockedWords) + "\nblockedCreators=" + encode(blockedCreators) + "\n";
        byte[] bytes = data.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > 8192) throw new IllegalArgumentException("Settings asset exceeds 8192 bytes");
        return bytes;
    }
    private static String encode(String value) {
        if (value == null || value.length() > 2048) throw new IllegalArgumentException("Text option too long");
        StringBuilder b = new StringBuilder();
        for (int i=0; i<value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isHighSurrogate(c)) {
                if (i+1 >= value.length() || !Character.isLowSurrogate(value.charAt(i+1)))
                    throw new IllegalArgumentException("Malformed UTF-16");
                if (Character.getType(Character.toCodePoint(c, value.charAt(i+1))) == Character.FORMAT)
                    throw new IllegalArgumentException("Unsupported format character");
                b.append(c).append(value.charAt(++i));
                continue;
            }
            if (Character.isLowSurrogate(c) || Character.getType(c) == Character.FORMAT || (Character.isISOControl(c) && c!='\n' && c!='\r' && c!='\t'))
                throw new IllegalArgumentException("Unsupported control character");
            switch (c) {
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                case ' ': case '=': case ':': case '#': case '!': b.append('\\').append(c); break;
                default: b.append(c);
            }
        }
        return b.toString();
    }
}
