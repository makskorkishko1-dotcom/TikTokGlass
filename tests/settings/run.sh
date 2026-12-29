#!/usr/bin/env sh
set -eu
here=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
root=$(CDPATH= cd -- "$here/../.." && pwd)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT HUP INT TERM
compile() {
    if command -v javac >/dev/null 2>&1; then javac "$@"
    else java -m jdk.compiler/com.sun.tools.javac.Main "$@"
    fi
}
# Compile the real patch module contract to the same Java 11 API/class target
# used by Morphe's Kotlin patch module. Extension remains Java 17 as before.
compile -encoding UTF-8 --release 11 -d "$tmp" \
    "$root/patches/src/main/java/app/tiktokglass/patches/PatchContract.java" \
    "$root/tests/PatchContractTest.java"
python3 - "$tmp/app/tiktokglass/patches/PatchContract.class" <<'CHECK_CLASS'
from pathlib import Path
import sys
header=Path(sys.argv[1]).read_bytes()[:8]
assert len(header)==8 and header[:4]==b"\xca\xfe\xba\xbe" and int.from_bytes(header[6:8],"big")==55
print("PASS production PatchContract Java 11 class major 55")
CHECK_CLASS
java -cp "$tmp" PatchContractTest
compile -encoding UTF-8 -source 17 -target 17 -cp "$tmp" -d "$tmp" \
    "$root/extensions/tiktokglass/src/main/java/app/tiktokglass/extension/GlassSettings.java" \
    "$here/android/content/Context.java" "$here/android/content/res/AssetManager.java" \
    "$here/GlassSettingsTest.java" "$here/SettingsRoundTripTest.java"
java -cp "$tmp" app.tiktokglass.extension.GlassSettingsTest
java -cp "$tmp" app.tiktokglass.extension.GlassSettingsTest missing
java -cp "$tmp" app.tiktokglass.extension.GlassSettingsTest disabled
java -cp "$tmp" app.tiktokglass.extension.SettingsRoundTripTest
