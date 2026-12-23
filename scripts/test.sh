#!/usr/bin/env sh
set -eu

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
BUILD="$ROOT/build/test-classes"
mkdir -p "$BUILD"
find "$ROOT/src/main/java" "$ROOT/src/test/java" -name '*.java' -print | sort | xargs javac -d "$BUILD"
java -cp "$BUILD" learning.snapshot.CreatorSnapshotTest
