#!/usr/bin/env bash
set -euo pipefail
dir=$(mktemp -d)
trap 'rm -rf "$dir"' EXIT
j=app/src/main/java/id/wok/antiiklan
javac -d "$dir" "$j"/{DomainRules,BackupCipher,BlockLog}.java tests/id/wok/antiiklan/{PolicyTest,BlockLogTest}.java
java -ea -cp "$dir" id.wok.antiiklan.PolicyTest
java -ea -cp "$dir" id.wok.antiiklan.BlockLogTest
python3 tests/check-update.py
java bench/Matcher.java
if command -v rustc >/dev/null; then
    rustc -O bench/matcher.rs -o "$dir/matcher"
    "$dir/matcher"
fi
bash native/build.sh host
