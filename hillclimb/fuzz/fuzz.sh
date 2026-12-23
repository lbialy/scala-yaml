#!/usr/bin/env bash
# Differential fuzzing of the working tree's core (JVM classes; compile them first: sbt core/compile)
# against a reference commit. Exit 1 on a difference.
#
#   hillclimb/fuzz/fuzz.sh [--count N] [--ref COMMIT] [--seed N]
#
# The reference is built once and kept in ~/.cache/scala-yaml-fuzz. The default is E1 (5986e81):
# main's behaviour before this hill climb.
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd); ROOT=$(cd "$HERE/../.." && pwd)
count=1500000 ref=5986e81 seed=$RANDOM
while [[ $# -gt 0 ]]; do
  case $1 in
    --count) count=$2; shift 2 ;;
    --ref) ref=$2; shift 2 ;;
    --seed) seed=$2; shift 2 ;;
    *) echo "unknown option $1" >&2; exit 2 ;;
  esac
done
sha=$(git -C "$ROOT" rev-parse --verify "$ref^{commit}")
CACHE=${XDG_CACHE_HOME:-$HOME/.cache}/scala-yaml-fuzz; REF=$CACHE/$sha
CLASSES=core/jvm/target/scala-3.3.9/classes
if [[ ! -e $REF/classpath ]]; then
  rm -rf "$REF"; mkdir -p "$REF/src"
  git -C "$ROOT" archive "$sha" | tar -x -C "$REF/src"
  (cd "$REF/src" && sbt -batch core/compile "export core/Runtime/dependencyClasspath") > "$REF/build.log" 2>&1 \
    || { tail -30 "$REF/build.log" >&2; exit 2; }
  cp -r "$REF/src/$CLASSES" "$REF/classes"; rm -rf "$REF/src"
  grep '\.jar' "$REF/build.log" | tail -1 > "$REF/classpath"
fi
BIN=$CACHE/fuzz-$(sha256sum "$HERE/Fuzz.java" | cut -c1-16)
[[ -e $BIN/Fuzz.class ]] || javac -d "$BIN" "$HERE/Fuzz.java"
echo "reference $sha, seed $seed"
java -Xss64m -cp "$BIN:$(cat "$REF/classpath")" Fuzz "$REF/classes/" "$ROOT/$CLASSES/" \
  "$ROOT/integration-tests/yaml-test-suite" "$count" "$seed" 2>&1 | cut -c1-1500
