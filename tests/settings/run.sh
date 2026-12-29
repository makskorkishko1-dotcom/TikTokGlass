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
compile -encoding UTF-8 -source 17 -target 17 -d "$tmp" \
    "$root/extensions/tiktokglass/src/main/java/app/tiktokglass/extension/GlassSettings.java" \
    "$root/patches/src/main/java/app/tiktokglass/patches/PatchContract.java" \
    "$here/android/content/Context.java" "$here/android/content/res/AssetManager.java" \
    "$here/GlassSettingsTest.java" "$here/SettingsRoundTripTest.java" "$root/tests/PatchContractTest.java"
java -cp "$tmp" PatchContractTest
java -cp "$tmp" app.tiktokglass.extension.GlassSettingsTest
java -cp "$tmp" app.tiktokglass.extension.GlassSettingsTest missing
java -cp "$tmp" app.tiktokglass.extension.GlassSettingsTest disabled
java -cp "$tmp" app.tiktokglass.extension.SettingsRoundTripTest
