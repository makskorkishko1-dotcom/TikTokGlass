package app.tiktokglass.extension;
import android.content.Context;
import android.content.res.AssetManager;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class GlassSettingsTest {
    private static final String VALID =
            "glassEnabled=true\nopacityPercent=72\nlikeSizePercent=110\notherSizePercent=90\n"
            + "filterEnabled=true\npromoPresetEnabled=true\nblockedWords=GGSEL\\nТест\n"
            + "blockedCreators=@creator\n";
    static byte[] utf(String s) { return s.getBytes(StandardCharsets.UTF_8); }
    static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    static GlassSettings.Config parse(String text) throws Exception {
        return GlassSettings.read(new ByteArrayInputStream(utf(text)));
    }
    static void reject(byte[] b) throws Exception {
        try {
            GlassSettings.read(new ByteArrayInputStream(b));
            throw new AssertionError("accepted invalid asset");
        } catch (IOException | IllegalArgumentException expected) { }
    }
    public static void main(String[] args) throws Exception {
        check(!GlassSettings.glassEnabled() && !GlassSettings.filterEnabled());
        GlassSettings.initialize(null);
        check(!GlassSettings.glassEnabled());
        GlassSettings.Config v = parse(VALID);
        check(v.glassEnabled && v.filterEnabled && v.promoPresetEnabled);
        check(v.opacityPercent == 72 && v.likeSizePercent == 110 && v.otherSizePercent == 90);
        check(v.blockedWords.equals("GGSEL\nТест") && v.blockedCreators.equals("@creator"));
        for (String invalid : Arrays.asList(
                "", VALID + "glassEnabled=false\n", VALID + "unknownKey=true\n",
                VALID.replace("filterEnabled=true\n", ""),
                VALID.replace("glassEnabled=true", "glassEnabled=yes"),
                VALID.replace("opacityPercent=72", "opacityPercent=19"),
                VALID.replace("opacityPercent=72", "opacityPercent=101"),
                VALID.replace("likeSizePercent=110", "likeSizePercent=74"),
                VALID.replace("otherSizePercent=90", "otherSizePercent=126"),
                VALID.replace("blockedWords=GGSEL\\nТест", "blockedWords=" + "x".repeat(2049)),
                VALID.replace("blockedCreators=@creator", "blockedCreators=bad\\u0000"),
                VALID.replace("blockedCreators=@creator", "blockedCreators=bad\\u202E"),
                VALID.replace("blockedCreators=@creator", "blockedCreators=bad\\uD800"))) {
            reject(utf(invalid));
        }
        reject(new byte[GlassSettings.MAX_BYTES + 1]);
        reject(new byte[]{(byte)0xc0, (byte)0xaf});

        AssetManager assets = new AssetManager(args.length == 0 ? utf(VALID) :
                ("missing".equals(args[0]) ? null :
                utf(VALID.replace("filterEnabled=true", "filterEnabled=false"))));
        GlassSettings.initialize(new Context(assets));
        GlassSettings.initialize(new Context(assets));
        check(assets.opens == 1);
        if (args.length == 0) {
            check(GlassSettings.glassEnabled() && GlassSettings.filterEnabled()
                    && GlassSettings.promoPresetEnabled());
            check(GlassSettings.likeSizePercent() == 110
                    && GlassSettings.otherSizePercent() == 90);
            check(GlassSettings.blockedWords().equals("GGSEL\nТест")
                    && GlassSettings.blockedCreators().equals("@creator"));
        } else if ("missing".equals(args[0])) {
            check(!GlassSettings.glassEnabled() && !GlassSettings.filterEnabled()
                    && GlassSettings.blockedWords().isEmpty());
        } else {
            check(GlassSettings.glassEnabled() && !GlassSettings.filterEnabled()
                    && !GlassSettings.promoPresetEnabled()
                    && GlassSettings.blockedWords().isEmpty() && GlassSettings.blockedCreators().isEmpty());
        }
        System.out.println("PASS actual GlassSettings entrypoint: bounded strict local asset, safe defaults, disabled filter, no repeated reads.");
    }
}
