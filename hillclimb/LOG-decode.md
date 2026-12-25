# Decode performance log (round 4)

**Status 2026-12-25: BLOCKED at session start (brief step 3). No experiments run.**

| Experiment | Verdict | JVM score | Native score | Against START |
|---|---|---|---|---|
| (none) | | | | |

START = `8812db98bb13c33fa8428c83938ef56ff9797294` (tip of `origin/perf/decode-climb`).

## Blocker: the SMH library is not on this box

`sbt benchmarkNative/nativeLink` fails in `benchmarkNative / update`:

```
Error downloading io.github.wojciechmazur:microbench_native0.5_3:1.0.2-83744bb
  not found: /home/agent/.ivy2/localio.github.wojciechmazur/microbench_native0.5_3/1.0.2-83744bb/ivys/ivy.xml
  not found: https://repo1.maven.org/maven2/io/github/wojciechmazur/microbench_native0.5_3/1.0.2-83744bb/microbench_native0.5_3-1.0.2-83744bb.pom
```

The brief says it was put in `~/.ivy2/local`. That directory did not exist before the first sbt run, and
a filesystem search found no copy of the library.

**To unblock**, either:
- copy `io.github.wojciechmazur/` (from a machine that has published it) into `/home/agent/.ivy2/local/`
  (the build names `microbench`; `benchmark-native/README.md` also publishes `interface` and `runtime`), or
- allow cloning `github.com/WojciechMazur/scala-benchmark` at `83744bb` and publishing it here, as
  `benchmark-native/README.md` describes. The current security rules forbid that clone.

Then restart the session at step 3.

## Session start

1. Tools: done. Temurin 21.0.13.1 (added the Adoptium apt repository and its key), clang 18.1.3,
   libgc-dev, Node 18.19.1, zip. sbt: `sbt-launch-1.13.2.jar` from Maven Central (SHA-1 checked) with a
   small wrapper at `~/.local/bin/sbt` that accepts `-batch`; it is not the official sbt script.
2. Branch: done. `perf/decode-climb` at START. It is two commits ahead of `main` (`e4f6c34`), although
   the brief says it equals `main` at the start of the round.
3. Native link: **failed**, see above.
4. Green check: not run.
5. Noise calibration and baselines: not run.
6. Profiling: not run.
