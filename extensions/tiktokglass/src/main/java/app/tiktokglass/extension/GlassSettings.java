/*
 * Copyright 2026 TikTokGlass contributors
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * Original, narrowly scoped preference reader. The patch-generated asset is local
 * to the user's authorized app; no account, network, files outside assets or telemetry.
 */
package app.tiktokglass.extension;

import android.content.Context;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;

public final class GlassSettings {
    static final String ASSET_PATH = "tiktokglass/settings.properties";
    static final int MAX_BYTES = 8192;
    static final int MAX_LIST_CHARS = 2048;
    private static final Set<String> KEYS = new HashSet<>(Arrays.asList(
            "glassEnabled", "opacityPercent", "likeSizePercent", "otherSizePercent",
            "filterEnabled", "promoPresetEnabled", "blockedWords", "blockedCreators"));

    static final class Config {
        final boolean glassEnabled, filterEnabled, promoPresetEnabled;
        final int opacityPercent, likeSizePercent, otherSizePercent;
        final String blockedWords, blockedCreators;

        Config(boolean glass, int opacity, int like, int other, boolean filter,
                boolean preset, String words, String creators) {
            glassEnabled = glass;
            opacityPercent = opacity;
            likeSizePercent = like;
            otherSizePercent = other;
            filterEnabled = filter;
            promoPresetEnabled = preset;
            blockedWords = words;
            blockedCreators = creators;
        }
    }

    // A missing, unrecognized or malformed asset never turns on a modification.
    private static final Config SAFE_DEFAULTS =
            new Config(false, 72, 100, 100, false, false, "", "");
    private static volatile Config config = SAFE_DEFAULTS;
    private static volatile boolean loaded;

    private GlassSettings() {}

    /** Called from the reviewed host Activity or proven rail binding. No Context is retained. */
    public static void initialize(Context context) {
        if (loaded || context == null) return;
        synchronized (GlassSettings.class) {
            if (loaded) return;
            try (InputStream input = context.getAssets().open(ASSET_PATH)) {
                config = read(input);
            } catch (IOException | RuntimeException ignored) {
                config = SAFE_DEFAULTS;
            } finally {
                // Do not retry on every frame/feed entry if an incompatible asset is absent.
                loaded = true;
            }
        }
    }

    public static boolean glassEnabled() { return config.glassEnabled; }
    public static int opacityPercent() { return config.opacityPercent; }
    public static int likeSizePercent() { return config.likeSizePercent; }
    public static int otherSizePercent() { return config.otherSizePercent; }
    public static boolean filterEnabled() { return config.filterEnabled; }
    public static boolean promoPresetEnabled() { return config.filterEnabled && config.promoPresetEnabled; }
    public static String blockedWords() { return config.filterEnabled ? config.blockedWords : ""; }
    public static String blockedCreators() { return config.filterEnabled ? config.blockedCreators : ""; }

    static Config read(InputStream input) throws IOException {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        byte[] buffer = new byte[512];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (count == 0 || count > MAX_BYTES - data.size()) {
                throw new IOException("Invalid TikTokGlass settings asset");
            }
            data.write(buffer, 0, count);
        }
        if (data.size() == 0) throw new IOException("Invalid TikTokGlass settings asset");

        Properties fields = new Properties() {
            @Override public synchronized Object put(Object key, Object value) {
                if (!(key instanceof String) || !KEYS.contains(key) || containsKey(key)) {
                    throw new IllegalArgumentException("Invalid TikTokGlass settings key");
                }
                return super.put(key, value);
            }
        };
        try (InputStreamReader reader = new InputStreamReader(
                new ByteArrayInputStream(data.toByteArray()),
                StandardCharsets.UTF_8.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT))) {
            fields.load(reader);
        }
        if (!fields.stringPropertyNames().equals(KEYS)) {
            throw new IllegalArgumentException("Missing TikTokGlass settings");
        }

        return new Config(
                booleanValue(fields, "glassEnabled"),
                integerValue(fields, "opacityPercent", 20, 100),
                integerValue(fields, "likeSizePercent", 75, 125),
                integerValue(fields, "otherSizePercent", 75, 125),
                booleanValue(fields, "filterEnabled"),
                booleanValue(fields, "promoPresetEnabled"),
                textValue(fields, "blockedWords"),
                textValue(fields, "blockedCreators"));
    }

    private static boolean booleanValue(Properties fields, String key) {
        String v = fields.getProperty(key);
        if ("true".equals(v)) return true;
        if ("false".equals(v)) return false;
        throw new IllegalArgumentException("Invalid TikTokGlass boolean");
    }

    private static int integerValue(Properties fields, String key, int min, int max) {
        String v = fields.getProperty(key);
        if (v == null || !v.matches("[0-9]{1,3}")) {
            throw new IllegalArgumentException("Invalid TikTokGlass number");
        }
        int n = Integer.parseInt(v);
        if (n < min || n > max) throw new IllegalArgumentException("TikTokGlass setting out of range");
        return n;
    }

    private static String textValue(Properties fields, String key) {
        String v = fields.getProperty(key);
        if (v == null || v.length() > MAX_LIST_CHARS) {
            throw new IllegalArgumentException("TikTokGlass list too long");
        }
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            if ((Character.isISOControl(c) && c != '\n' && c != '\r' && c != '\t')
                    || Character.getType(c) == Character.FORMAT) {
                throw new IllegalArgumentException("Invalid TikTokGlass list text");
            }
            if (Character.isHighSurrogate(c)) {
                if (i + 1 >= v.length() || !Character.isLowSurrogate(v.charAt(i + 1))
                        || Character.getType(Character.toCodePoint(c, v.charAt(i + 1)))
                        == Character.FORMAT) {
                    throw new IllegalArgumentException("Invalid TikTokGlass list text");
                }
                i++;
            } else if (Character.isLowSurrogate(c)) {
                throw new IllegalArgumentException("Invalid TikTokGlass list text");
            }
        }
        return v;
    }
}
