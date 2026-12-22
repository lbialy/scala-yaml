#!/usr/bin/env bash
# Interleaved A/B throughput and allocation comparison of the working tree (B) against a commit (A),
# on the JVM (JMH) or on Scala Native (SMH). See perf/README.md, "A/B comparisons".
#
#   perf/ab.sh --platform jvm|native --ref <commit> [--rounds N] [--bench REGEX] [--jmh "ARGS"] [--out DIR]
#
# A is <commit>'s core/ measured with this tree's harness (build.sbt, project/, benchmark/,
# benchmark-native/), so only core/ differs between the two sides. Runs alternate A B A B ...;
# perf/ab_compare.py prints the mean per benchmark, the delta, and whether every B run beat (or lost
# to) every A run. Exit 0 always when the runs succeed; the verdict is for the reader.
set -euo pipefail

ROOT=$(cd "$(dirname "$0")/.." && pwd)
platform=jvm ref="" rounds=3 bench=CorpusBench jmh="" out=""
while [[ $# -gt 0 ]]; do
  case $1 in
    --platform) platform=$2; shift 2 ;;
    --ref) ref=$2; shift 2 ;;
    --rounds) rounds=$2; shift 2 ;;
    --bench) bench=$2; shift 2 ;;
    --jmh) jmh=$2; shift 2 ;;
    --out) out=$2; shift 2 ;;
    *) echo "unknown option $1" >&2; exit 2 ;;
  esac
done
[[ -n $ref ]] || { echo "--ref is required" >&2; exit 2; }
[[ $platform == jvm || $platform == native ]] || { echo "--platform jvm|native" >&2; exit 2; }
sha=$(git -C "$ROOT" rev-parse --verify "$ref^{commit}")
[[ -n $jmh ]] || jmh="-f 1 -wi 4 -i 5 -w 1s -r 1s -prof gc"
[[ -n $out ]] || out="$ROOT/perf/out/ab/$(date +%Y%m%d-%H%M%S)-$platform"
mkdir -p "$out"

LOCK=/tmp/scala-yaml-perf-gate.lock
if mkdir "$LOCK" 2>/dev/null; then
  echo $$ > "$LOCK/pid"
  trap 'rm -rf "$LOCK"' EXIT
else
  pid=$(cat "$LOCK/pid" 2>/dev/null || true)
  if [[ -n $pid ]] && kill -0 "$pid" 2>/dev/null; then
    echo "another gate or A/B run holds $LOCK (pid $pid)" >&2; exit 2
  fi
  rm -rf "$LOCK"; mkdir "$LOCK"; echo $$ > "$LOCK/pid"; trap 'rm -rf "$LOCK"' EXIT
fi

# side A: a worktree at <commit> with this tree's harness copied over
WT=/tmp/scala-yaml-ab/ref-$sha
if [[ ! -d $WT ]]; then
  mkdir -p /tmp/scala-yaml-ab
  git -C "$ROOT" worktree add --detach "$WT" "$sha" >/dev/null
fi
git -C "$WT" checkout -q --detach "$sha"
git -C "$WT" reset -q --hard "$sha"
git -C "$WT" clean -qfdx -e target -e '**/target'
cp "$ROOT/build.sbt" "$WT/build.sbt"
for d in project benchmark benchmark-native; do
  mkdir -p "$WT/$d"
  rsync -a --delete --exclude target --exclude .bsp --exclude metals.sbt "$ROOT/$d/" "$WT/$d/"
done
if ! git -C "$WT" diff --quiet "$sha" -- core; then
  echo "core/ of the reference worktree drifted from $sha" >&2; exit 2
fi

echo "A = $sha (core) + working-tree harness; B = $ROOT working tree; platform $platform; $rounds rounds"
echo "jmh args: $jmh $bench"
echo "output: $out"

run_sbt() { (cd "$1" && sbt -batch "$2") > "$3" 2>&1 || { tail -30 "$3" >&2; exit 2; }; }

if [[ $platform == native ]]; then
  BIN=benchmark-native/target/scala-3.3.9/benchmarknative
  for side in A B; do
    dir=$([[ $side == A ]] && echo "$WT" || echo "$ROOT")
    echo "linking $side"
    run_sbt "$dir" benchmarkNative/nativeLink "$out/link-$side.log"
    cp "$dir/$BIN" "$out/bench-$side"
  done
fi

for r in $(seq "$rounds"); do
  for side in A B; do
    json="$out/$side-$r.json"
    echo "round $r: $side"
    if [[ $platform == native ]]; then
      # shellcheck disable=SC2086
      "$out/bench-$side" $jmh -rf json -rff "$json" "$bench" > "$out/$side-$r.log" 2>&1 \
        || { tail -30 "$out/$side-$r.log" >&2; exit 2; }
    else
      dir=$([[ $side == A ]] && echo "$WT" || echo "$ROOT")
      run_sbt "$dir" "benchmark/Jmh/run $jmh -rf json -rff $json $bench" "$out/$side-$r.log"
    fi
  done
done

python3 "$ROOT/perf/ab_compare.py" "$out" | tee "$out/summary.txt"
