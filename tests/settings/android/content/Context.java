package android.content;
import android.content.res.AssetManager;
public final class Context {
    private final AssetManager assets;
    public Context(AssetManager value) { assets = value; }
    public AssetManager getAssets() { return assets; }
}
