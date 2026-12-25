#!/usr/bin/env bash
# Runs scala-yaml and other YAML libraries on the same inputs and writes a Markdown report.
# See compare/README.md.
#
#   compare/run.sh [--only jvm,native,python,node,go,rust,c,ruby,dotnet] [--quick]
#
# Results go to compare/out/<time>/: one .jsonl (or JMH .json) per harness, a .log per harness, and
# report.md, which is also printed. A harness whose toolchain is missing is skipped.
set -uo pipefail
cd "$(dirname "$0")/.."
ROOT=$PWD
IN=$ROOT/benchmark/src/main/resources

ALL=jvm,native,python,node,go,rust,c,ruby,dotnet
only=$ALL
WARMUP=${WARMUP:-3} ITERS=${ITERS:-5} ITER_TIME=${ITER_TIME:-1}
JMH=${JMH:-"-f 1 -wi 4 -i 5 -w 1s -r 1s"}
while [[ $# -gt 0 ]]; do
  case $1 in
    --only) only=$2; shift 2 ;;
    --quick) WARMUP=0.5 ITERS=1 ITER_TIME=0.5 JMH="-f 1 -wi 1 -i 1 -w 1s -r 1s"; shift ;;
    *) echo "usage: compare/run.sh [--only $ALL] [--quick]" >&2; exit 2 ;;
  esac
done

out=$ROOT/compare/out/$(date +%Y%m%d-%H%M%S)
mkdir -p "$out"
echo "settings: warmup ${WARMUP}s, $ITERS x ${ITER_TIME}s; JMH: $JMH" | tee "$out/settings.txt"
uname -a >> "$out/settings.txt"

want() { [[ ",$only," == *",$1,"* ]]; }
have() { command -v "$1" > /dev/null 2>&1; }
# step <name> <command...>: runs a harness, JSON lines to <name>.jsonl, everything else to <name>.log
step() {
  local name=$1; shift
  echo "== $name"
  if ! "$@" > "$out/$name.jsonl" 2> "$out/$name.log"; then
    echo "   $name failed; see $out/$name.log" | tee -a "$out/failures.txt"
  fi
}
skip() { echo "== $1: skipped ($2)" | tee -a "$out/failures.txt"; }
H="$WARMUP $ITERS $ITER_TIME"

if want jvm; then
  step jvm-check sbt -Dsbt.supershell=false "benchmarkCompare/runMain org.virtuslab.yaml.compare.Check"
  echo "== jvm (JMH)"
  sbt -Dsbt.supershell=false "benchmarkCompare/Jmh/run $JMH -rf json -rff $out/jmh-jvm.json JvmCompare" \
    > "$out/jvm.log" 2>&1 || echo "   jvm failed; see $out/jvm.log" | tee -a "$out/failures.txt"
fi

if want native; then
  # scala-yaml only: the events and tree levels of benchmark/'s CorpusBench and ParsingBench, via SMH
  echo "== native (SMH)"
  BIN=benchmark-native/target/scala-3.3.9/benchmarknative
  if sbt -Dsbt.supershell=false benchmarkNative/nativeLink > "$out/native.log" 2>&1; then
    "$BIN" $JMH -rf json -rff "$out/jmh-native.json" '(CorpusBench|ParsingBench)\.fromStringTo(Events|Node)' \
      >> "$out/native.log" 2>&1 || echo "   native failed; see $out/native.log" | tee -a "$out/failures.txt"
  else
    echo "   native link failed (needs the SMH build: benchmark-native/README.md); see $out/native.log" \
      | tee -a "$out/failures.txt"
  fi
fi

if want python; then
  if have python3; then
    (cd compare/python && { [[ -x .venv/bin/python ]] || { python3 -m venv .venv && .venv/bin/pip -q install -r requirements.txt; }; })
    step python compare/python/.venv/bin/python compare/python/bench.py "$IN" $H
  else skip python "no python3"; fi
fi

if want node; then
  if have node && have npm; then
    (cd compare/node && { [[ -d node_modules ]] || npm ci --silent; })
    step node node compare/node/bench.mjs "$IN" $H
  else skip node "no node/npm"; fi
fi

if want go; then
  if have go; then
    (cd compare/go && go build -o bench .) && step go compare/go/bench "$IN" $H
  else skip go "no go"; fi
fi

if want rust; then
  if have cargo; then
    (cd compare/rust && cargo build -q --release) && step rust compare/rust/target/release/scala-yaml-compare "$IN" $H
  else skip rust "no cargo"; fi
fi

if want c; then
  if have cc; then
    compare/c/build.sh && step c compare/c/bench "$IN" $H
  else skip c "no C compiler"; fi
fi

if want ruby; then
  if have ruby; then step ruby ruby compare/ruby/bench.rb "$IN" $H
  else skip ruby "no ruby"; fi
fi

if want dotnet; then
  if have dotnet; then
    (cd compare/dotnet && dotnet build -c Release -o out > /dev/null) && step dotnet dotnet compare/dotnet/out/Bench.dll "$IN" $H
  else skip dotnet "no dotnet"; fi
fi

python3 compare/report.py "$out" | tee "$out/report.md"
echo
echo "results: $out"
