package android.content.res;
import java.io.ByteArrayInputStream;
import java.io.FileNotFoundException;
import java.io.InputStream;
public final class AssetManager {
    private final byte[] data;
    public int opens;
    public AssetManager(byte[] value) { data = value; }
    public InputStream open(String name) throws FileNotFoundException {
        if (!name.equals("tiktokglass/settings.properties")) throw new AssertionError("wrong asset");
        opens++;
        if (data == null) throw new FileNotFoundException();
        return new ByteArrayInputStream(data);
    }
}
