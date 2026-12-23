#!/usr/bin/env sh
set -eu

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
BUILD="$ROOT/build/classes"
mkdir -p "$BUILD"
find "$ROOT/src/main/java" -name '*.java' -print | sort | xargs javac -d "$BUILD"
SNAPSHOT_BUCKET="${SNAPSHOT_BUCKET:-creator-learning-demo-$(date +%s)-$$}" \
  java -cp "$BUILD" learning.snapshot.NightlySnapshotApplication --once --cleanup
