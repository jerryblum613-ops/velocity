#!/usr/bin/env bash
# Fetch the two Android framework jars Robolectric resolves at test time.
set -euo pipefail
function prepare_framework() {
  local version="$1" digest="$2"
  local path="org/robolectric/android-all-instrumented/$version"
  local directory="$HOME/.m2/repository/$path"
  local file="android-all-instrumented-$version.jar"
  mkdir -p "$directory"
  cd "$directory"
  if echo "$digest  $file" | sha256sum --check --status 2>/dev/null; then return; fi
  for mirror in https://maven-central.storage-download.googleapis.com/maven2 https://repo.maven.apache.org/maven2; do
    if curl --retry 2 --retry-delay 3 --max-time 120 -fsSL "$mirror/$path/$file" -o "$file.part" &&
        echo "$digest  $file.part" | sha256sum --check; then
      mv "$file.part" "$file"
      return
    fi
  done
  echo "Cannot obtain verified $version" >&2
  exit 1
}
prepare_framework 14-robolectric-10818077-i7 3fdac2d463f431c6b8d83b9d0ca739e795de75fffedee648c6761bd4bd864701
prepare_framework 15-robolectric-12650502-i7 33c2d7cc4186d4605269d5d411fa1818972c5b30a9f70bfbbd3d430b076af52f
