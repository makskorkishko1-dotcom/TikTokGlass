#!/usr/bin/env python3
"""Narrow fail-closed output validation; does not certify application or signing."""
import hashlib
from pathlib import Path, PurePosixPath
import subprocess
import sys
import zipfile

LIMIT = 16 * 1024 * 1024
NOTICES = {
    "tiktokglass/LICENSE": "3972dc9744f6499f0f9b2dbf76696f2ae7ad8af9b23dde66d6af86c9dfb36986",
    "tiktokglass/NOTICE": "a2e77c12be14c8529e06d011127fdac2338220574e46cae79d6ffb2c0c193318",
}
BAD_SUFFIXES = (".apk", ".apks", ".aab", ".ipa", ".mpp", ".mpe", ".jks", ".keystore", ".pem", ".key",
                ".mp3", ".m4a", ".wav", ".ogg", ".flac", ".jar", ".so", ".dex")
def require(condition, message):
    if not condition:
        raise ValueError(message)

def verify_source(root):
    tracked = subprocess.check_output(["git", "ls-files", "-z"], cwd=root).decode().split("\0")
    for name in filter(None, tracked):
        p = root / name
        require(not p.is_symlink() and p.is_file(), "Unexpected tracked input type")
        require(not name.lower().endswith(BAD_SUFFIXES) and "/build/" not in name, "Unexpected binary input")
        require(p.stat().st_size <= 1024 * 1024, "Unexpected large input")
    for key, digest in NOTICES.items():
        require(hashlib.sha256((root / 'patches/src/main/resources' / key).read_bytes()).hexdigest() == digest,
                "Notice bytes changed")
    require(not (root / "morphe-signing.pub").exists() and not (root / "morphe-signing.key").exists(),
            "Signing materials not expected")

def verify_archive(path, expected_notices=NOTICES):
    require(path.is_file() and not path.is_symlink() and 0 < path.stat().st_size <= LIMIT, "Invalid bundle size/type")
    with zipfile.ZipFile(path) as z:
        files = [x for x in z.infolist() if not x.is_dir()]
        names = [x.filename for x in files]
        require(len(names) == len(set(names)) and len(names) < 4000, "Unexpected duplicate/member count")
        require(sum(x.file_size for x in files) <= LIMIT, "Unexpected expanded size")
        for x in files:
            name = x.filename
            p = PurePosixPath(name)
            require(not p.is_absolute() and ".." not in p.parts and "\\" not in name, "Unsafe archive path")
            require(not name.lower().endswith((".apk", ".apks", ".aab", ".ipa", ".mpp", ".jks", ".key", ".jar", ".so",
                ".mp3", ".m4a", ".wav", ".ogg", ".flac")), "Unexpected nested payload")
            if name.lower().endswith(".mpe"):
                require(name == "extensions/tiktokglass.mpe", "Unexpected extension payload")
            if name.lower().endswith(".class"):
                require(name.startswith("app/tiktokglass/patches/"), "Unexpected bundled class")
        required = {"classes.dex", "extensions/tiktokglass.mpe",
                    "app/tiktokglass/patches/TikTokGlassPatchKt.class",
                    "app/tiktokglass/patches/PatchContract.class",
                    "META-INF/morphe/patch-classes", *expected_notices}
        require(required.issubset(names), "Missing patch classes/dex/extension/attribution")
        require(z.testzip() is None, "Bundle CRC failure")
        for name, digest in expected_notices.items():
            require(hashlib.sha256(z.read(name)).hexdigest() == digest, "Notice bytes changed in bundle")
        patch_dex = z.read("classes.dex")
        extension_dex = z.read("extensions/tiktokglass.mpe")
        for data in (patch_dex, extension_dex):
            require(len(data) > 112 and data[:4] == b"dex\n" and data[7] == 0, "Invalid DEX header")
        for class_name in (b"GlassSettings", b"VisualRail", b"FeedFilter"):
            require(b"Lapp/tiktokglass/extension/" + class_name + b";" in extension_dex, "Missing extension class marker")
        require(b"app.tiktokglass.patches.TikTokGlassPatchKt" in z.read("META-INF/morphe/patch-classes"),
                "Missing patch index entry")
    print("Validated one unsigned patch bundle, SHA256", hashlib.sha256(path.read_bytes()).hexdigest())

def main():
    root = Path(__file__).resolve().parents[1]
    if sys.argv[1:] == ["source"]:
        verify_source(root)
        print("Source-only input checks passed")
    elif sys.argv[1:] == ["bundle"]:
        all_paths = list((root / "patches/build/libs").glob("*"))
        paths = [p for p in all_paths if p.suffix == ".mpp"]
        require(len(paths) == 1 and paths[0].name.startswith("patches-"), "Expected exactly one patch MPP")
        verify_archive(paths[0])
    else:
        raise SystemExit("Use source or bundle")
if __name__ == "__main__":
    main()
