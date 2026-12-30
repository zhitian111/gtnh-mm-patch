#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
source tools/setup.sh
name=matter-manipulator-0.0.51-GTNH.jar
J=${MM_ORIGINAL:-$D/$name}
printf '%s  %s\n' baaa14b418818dba8469421beca370011233096a577a9507431c830e73217946 "$J" | sha256sum -c -
work=$(mktemp -d build/compile.XXXXXX)
"$B/javac" -proc:none -cp "$asm" -d "$work/tools" tools/Patch.java
"$B/javac" --release 8 -Xlint:-options -proc:none -cp "$API:$D/*:$libs" -d "$work/classes" src/*.java
"$B/java" -cp "$work/tools:$asm" Patch "$J" "$work/classes"
python3 tools/pack.py "$J" "$work/classes" "build/$name"
unzip -tq "build/$name"
(cd build && sha256sum "$name" > SHA256SUMS)
