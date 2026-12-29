#!/usr/bin/env python3
from pathlib import Path
import hashlib
import tempfile
import zipfile
from verify_patch_bundle import verify_archive

def main():
    dex = b"dex\n039\0" + b"\0"*120
    ext = dex + b"Lapp/tiktokglass/extension/GlassSettings;Lapp/tiktokglass/extension/VisualRail;Lapp/tiktokglass/extension/FeedFilter;"
    payload = {
        "classes.dex": dex, "extensions/tiktokglass.mpe": ext,
        "app/tiktokglass/patches/TikTokGlassPatchKt.class": b"class",
        "app/tiktokglass/patches/PatchContract.class": b"class",
        "META-INF/morphe/patch-classes": b"app.tiktokglass.patches.TikTokGlassPatchKt",
        "tiktokglass/LICENSE": b"GPL fixture", "tiktokglass/NOTICE": b"notice fixture",
    }
    digests = {k: hashlib.sha256(payload[k]).hexdigest() for k in ("tiktokglass/LICENSE","tiktokglass/NOTICE")}
    with tempfile.TemporaryDirectory() as d:
        p = Path(d)/"patches-fixture.mpp"
        def write(entries):
            with zipfile.ZipFile(p,"w") as z:
                for k,v in entries.items():
                    z.writestr(k,v)
        write(payload)
        verify_archive(p,digests)
        for entries in ({**payload,"unwanted.apk":b"bad"}, {**payload,"../evil":b"bad"},
                        {**payload,"other/X.class":b"bad"}, {**payload,"extensions/other.mpe":ext},
                        {**payload,"tiktokglass/NOTICE":b"bad"}, {**payload,"classes.dex":b"not-dex"},
                        {**payload,"extensions/tiktokglass.mpe":dex},
                        {k:v for k,v in payload.items() if k!="META-INF/morphe/patch-classes"}):
            write(entries)
            try:
                verify_archive(p,digests)
            except ValueError:
                pass
            else:
                raise AssertionError("Accepted invalid fixture")
    print("Bundle shape guard positive and eight negative cases PASS (synthetic archive only)")
if __name__ == "__main__":
    main()
