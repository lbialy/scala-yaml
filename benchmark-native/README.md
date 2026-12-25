# benchmark-native

The JMH benchmarks of [`benchmark/`](../benchmark) compiled with Scala Native and run by
[SMH](https://github.com/WojciechMazur/scala-benchmark), the Scala MicroBenchmark Harness. SMH provides
the `org.openjdk.jmh` annotations on Native, derives each benchmark's harness at compile time, takes
JMH's command-line options and writes JMH's JSON (with an extra `native` key).

This module has no benchmarks of its own: it compiles the sources and resources of `benchmark/`
(`CorpusBench`, `ParsingBench`, `ComposeBench`, `DecodeAnyBench`, `DecodeStructBench`) plus one entry point,
[`NativeBenchMain`](src/main/scala/org/virtuslab/yaml/benchmark/NativeBenchMain.scala).

## Getting it to compile

The build depends on `io.github.wojciechmazur::microbench:1.0.2-83744bb`. **That version is not on
Maven Central**: the latest release, 1.0.1, has no profilers on Native (`-prof` fails with "Unsupported
benchmark option"), so the build uses SMH's main branch at commit `83744bb`, published to your local
Ivy repository. Without it, any task of `benchmarkNative` fails with an unresolved dependency on
`microbench_native0.5_3:1.0.2-83744bb`. Nothing else needs it: `core/test`, `coreNative/test`, the other
modules, CI and `perf/gate.sh` all work without it.

Publish it once per machine:

```bash
git clone https://github.com/WojciechMazur/scala-benchmark
cd scala-benchmark
git checkout 83744bb
sbt 'set ThisBuild / version := "1.0.2-83744bb"' \
  interfaceNative/publishLocal runtimeNative/publishLocal microbenchNative/publishLocal
```

- SMH builds with sbt 2 (its `project/build.properties` pins 2.1.1). The `sbt` launcher downloads it
  on its own; this repository stays on sbt 1.
- The version must be exactly `1.0.2-83744bb`, the one `build.sbt` names.
- The artifacts go to `~/.ivy2/local/io.github.wojciechmazur/` (or under `-Dsbt.ivy.home` if you set
  it, in which case pass the same flag to this build).
- Commit `83744bb` is built with Scala Native 0.5.14, which is why `project/plugin.sbt` uses 0.5.14.
  Keep the two in step if you move to another SMH commit.

Besides that you need the usual Scala Native toolchain (clang/LLVM; see the
[Scala Native setup guide](https://scala-native.org/en/stable/user/setup.html)).

Once SMH publishes a release with the profilers, switch `build.sbt` to it and delete this section.

## Running

```bash
sbt benchmarkNative/nativeLink                       # release-full, resources embedded; ~35-60 s
benchmark-native/target/scala-3.3.9/benchmarknative -f 2 -wi 3 -i 5 -prof gc CorpusBench

# or through sbt, which links first:
sbt "benchmarkNative/run -f 1 -wi 3 -i 5 -prof gc CorpusBench"
```

- Arguments are JMH's: a benchmark regex, `-f`, `-wi`, `-i`, `-w`, `-r`, `-p name=value`, `-rf json -rff
  out.json`, `-prof ...`. With no `-f/-wi/-i` the annotations of `CommonParams` apply (5 forks, 10 × 1 s
  warmup, 10 × 1 s measurement), which takes about an hour for all three classes.
- Profilers: `-prof gc` gives `gc.alloc.rate.norm` (B/op), `gc.count` and `gc.time` on every
  platform. `-prof stack`, and `-prof perfnorm` (needs `perf`), work on Linux only.
- The JVM flags in `CommonParams` (`@Fork(jvmArgs = ...)`) mean nothing on Native and are ignored with a
  warning.
- The binary is built in `release-full` mode with the corpus files embedded (`withEmbedResources`), so
  it runs from any directory.
- Native is noisy across binaries: two byte-identical copies of the same binary measured 2-2.5% apart
  on a dedicated Linux box, steadily, round after round. Treat Native differences of about 3% or less
  as noise.

## A/B comparisons

To compare the working tree with a commit on both platforms, use [`perf/ab.sh`](../perf/ab.sh)
(see [`perf/README.md`](../perf/README.md), "A/B comparisons"). With `--platform native` it links both
binaries once and runs them alternately:

```bash
perf/ab.sh --platform native --ref main --rounds 3 --bench 'CorpusBench|ParsingBench|ComposeBench'
```
