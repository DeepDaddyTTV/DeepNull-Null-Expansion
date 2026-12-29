#!/usr/bin/env bash
# Builds the DeepNull Reforged JAR this mod compiles against and puts it in libs/.
# Needs git and Java. Uses deepnull_commit from gradle.properties.
set -euo pipefail
cd "$(dirname "$0")/.."
prop() { sed -n "s/^$1=//p" gradle.properties; }
commit=$(prop deepnull_commit)
jar="deepnull-reforged-$(prop deepnull_version)-fabric-$(prop minecraft_version).jar"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
git init -q "$work"
git -C "$work" fetch -q --depth 1 https://github.com/DeepDaddyTTV/DeepNull-Reforged "$commit"
git -C "$work" checkout -q FETCH_HEAD
# Its own tests need more mods, and Fabric loads them in every development run.
sed -i.bak '/"fabric-gametest": \[/,/\],/d' "$work/src/main/resources/fabric.mod.json"
(cd "$work" && ./gradlew remapJar --no-daemon)
mkdir -p libs
cp "$work/build/libs/$jar" libs/
echo "libs/$jar is ready (DeepNull ${commit:0:8})"
