package app.tiktokglass.extension;
import app.tiktokglass.patches.PatchContract;
import android.content.Context;
import android.content.res.AssetManager;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
public final class SettingsRoundTripTest {
    private static void check(boolean ok) { if(!ok) throw new AssertionError(); }
    public static void main(String[] args) throws Exception {
        String words = "GGSEL\n Тест: 你好 = true! #42 \\ 🚀\r\nquoted\tword";
        String creators = "@one\n@two";
        byte[] b = PatchContract.settings(true, 100, 75, 125, true, true, words, creators);
        GlassSettings.Config v = GlassSettings.read(new ByteArrayInputStream(b));
        check(v.glassEnabled && v.filterEnabled && v.promoPresetEnabled &&
                v.opacityPercent == 100 && v.likeSizePercent == 75 && v.otherSizePercent == 125 &&
                v.blockedWords.equals(words) && v.blockedCreators.equals(creators));
        AssetManager assets = new AssetManager(b);
        GlassSettings.initialize(new Context(assets));
        check(GlassSettings.glassEnabled() && GlassSettings.blockedWords().equals(words)
                && GlassSettings.blockedCreators().equals(creators) && assets.opens == 1);
        // All supplementary format characters must also be rejected by the reader.
        String format = new String(Character.toChars(0xE0001));
        try { PatchContract.settings(true,72,100,100,true,false,format,"");
            throw new AssertionError("encoder accepted FORMAT");
        } catch(IllegalArgumentException expected) {}
        String direct = new String(b,StandardCharsets.UTF_8).replace(
                "blockedCreators=@one\\n@two", "blockedCreators="+format);
        try { GlassSettings.read(new ByteArrayInputStream(direct.getBytes(StandardCharsets.UTF_8)));
            throw new AssertionError("reader accepted FORMAT");
        } catch(IllegalArgumentException expected) {}
        System.out.println("PASS actual patch encoder -> runtime settings entrypoint: Unicode and escaped text, exact numeric bounds, supplementary FORMAT rejection.");
    }
}
