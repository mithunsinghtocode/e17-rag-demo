#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
classes=$(mktemp -d)
trap 'rm -rf "$classes"' EXIT
java --module jdk.compiler/com.sun.tools.javac.Main -d "$classes" \
    src/main/java/sunny/e17/E17Demo.java src/test/java/sunny/e17/EvidenceTest.java
java -cp "$classes" sunny.e17.EvidenceTest

output=$(java src/main/java/sunny/e17/E17Demo.java "What does E17 mean?" --model SUNNY-100 --revision R2)
printf '%s\n' "$output" | grep -Fq "baseline: answered | Hold the blue button"
printf '%s\n' "$output" | grep -Fq "sunny-200-r1-current#page=9"
printf '%s\n' "$output" | grep -Fq "grounded: answered | Pause the machine"
printf '%s\n' "$output" | grep -Fq "sunny-100-r2-current#page=7"
printf '%s\n' "PASS documented CLI entry point"
