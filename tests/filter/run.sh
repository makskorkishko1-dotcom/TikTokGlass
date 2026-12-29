#!/usr/bin/env sh
set -eu
here=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
repo=$(CDPATH= cd -- "$here/../.." && pwd)
temp=$(mktemp -d)
trap 'rm -rf "$temp"' EXIT HUP INT TERM
compile() {
  if command -v javac >/dev/null 2>&1; then
    javac "$@"
  else
    java -m jdk.compiler/com.sun.tools.javac.Main "$@"
  fi
}
for model in src public-field-model; do
  echo "Synthetic host accessor layout: $model"
  mkdir -p "$temp/$model"
  compile -encoding UTF-8 -d "$temp/$model" \
    "$repo/extensions/tiktokglass/src/main/java/app/tiktokglass/extension/LocalFeedRules.java" \
    "$repo/extensions/tiktokglass/src/main/java/app/tiktokglass/extension/FeedFilter.java" \
    "$here/src/app/tiktokglass/extension/GlassSettings.java" \
    "$here/src/app/tiktokglass/extension/FeedFilterTest.java" \
    "$here/$model/com/ss/android/ugc/aweme/feed/model/Aweme.java" \
    "$here/src/com/ss/android/ugc/aweme/feed/model/FeedItemList.java"
  java -cp "$temp/$model" app.tiktokglass.extension.FeedFilterTest
done
