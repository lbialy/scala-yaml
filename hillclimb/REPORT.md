# Round 3b report: full benchmarks and more hill climbing

Stopped on 2026-12-23 at the maintainer's request, while there were still ideas to try. This covers round 3b; the round 3a report is in the history of this file (commit `56c6b50`).

**Result:** against the old code (`1778aced`) the branch is now **124% faster on the JVM and 137% faster on Native** on `CorpusBench` (2 rounds), and allocates 57-60% less. At the start of round 3b it was 71% and 75% faster (full settings).

Round 3b ran 11 experiments: 4 accepted, 7 rejected. The final code is `0087916` (E23) on `perf/hill-climb`; later commits change only logs, patches, this report and two sentences in `PARSER.md`.

## Please look at

1. **Composing from a finished event list got slower on the JVM** (E23): `ComposeBench` cgmes-core -7.5% and cgmes-dynamics -8.4% over 3 rounds, TC57CIM +4.9% within noise. `parseYaml` no longer takes that path and gained 2-17%. `parseManyYamls` and `MultipleDocuments.KeepLast` still do. The cause is not proven; two attempts to fix it changed nothing.
2. **E22 and E23 are second attempts at rejected experiments.** E22 is E15 with the split of E9 added, so it is a different change. E23 is E14 unchanged, on the new base. E14 had failed twice on Native events (-2.3%), code it does not change, and that is within the Native noise. On the new base those benchmarks stayed inside the limits.
3. **E22 was close:** JVM events cgmes-dynamics was 1.48% slower, and the limit is 1.5%.
4. **The `Tokenizer` trait has three new abstract members** (see "Public API").

## Part 1: the round 3a code, full settings

Details are in `BENCH-FULL.md`. A is `1778aced`, B is E8 (`19d4dc1`), with 5 forks of 10+10 iterations per side.

| Class | JVM | JVM B/op | Native | Native B/op |
|---|---|---|---|---|
| CorpusBench | +71.31% | -41.61% | +74.83% | -37.97% |
| ParsingBench | +41.02% | -34.19% | +44.60% | -31.78% |
| ComposeBench | +29.77% | -43.32% | +95.61% | -33.15% |

- No benchmark was slower. The gate passed with the full profile.
- One of B's five JVM forks ran events cgmes-dynamics at half speed. In 40 shorter forks this did not come back, but three forks were 5-20% slow. In those three, `scanTokens` compiled to nearly twice its usual size. In the slowest, C2 had inlined the plain scalar scanner into it, reached its size limit and left frequent calls uninlined. This probably explains the half-speed fork too, but that is not shown. E22 splits `scanTokens` for this reason; the forks were not counted again afterwards.

## Accepted

The score is the geometric mean of the six `CorpusBench` throughput ratios against the previous commit. Comparing identical code gave -0.9% on the JVM and -2.4% on Native, so small Native differences mean little.

| Experiment | Commit | JVM | Native | Rounds |
|---|---|---|---|---|
| E13 plain scalars: one test for all ordinary characters, look back from a `#` | f302c55 | +7.11% | +9.77% | 5 |
| E22 tokens in arrays instead of objects, and one scanner method per kind of token | 2207d9e | +4.24% | +6.93% | 3 |
| E16 scan a plain block key together with its `:` | 192130e | +10.30% | +11.75% | 3 |
| E23 compose nodes while the events are parsed | 0087916 | +4.65% | +4.35% | 3 |

## Final position

Against `1778aced`, measured on the final code (2 rounds). All twelve results are clearly faster.

| Benchmark | JVM | JVM B/op | Native | Native B/op |
|---|---|---|---|---|
| events cgmes-core | +101.37% | -57.38% | +118.35% | -57.26% |
| events cgmes-dynamics | +97.26% | -58.44% | +135.26% | -57.74% |
| events TC57CIM | +106.98% | -58.62% | +124.09% | -58.80% |
| node cgmes-core | +109.85% | -58.32% | +108.56% | -56.68% |
| node cgmes-dynamics | +163.32% | -59.88% | +154.88% | -58.14% |
| node TC57CIM | +177.76% | -60.27% | +190.68% | -58.77% |
| **score** | **+123.96%** | | **+137.15%** | |

The other classes against E8, with 1 round and short settings, so only a rough picture:

| Class | JVM | Native |
|---|---|---|
| ParsingBench | +6.92% | +10.54% |
| ComposeBench | -5.07% | +23.30% |

Single benchmarks that went down in that one round, apart from JVM ComposeBench: JVM ParsingBench Events geo -3.3% and Struct geo -0.5%; Native ParsingBench Struct geo -4.1% and ComposeBench cgmes-core -6.8%. They were not measured again.

## Checks on the final code

- `scalafmtCheckAll`; core tests on the JVM (1118), Native (1075), Scala 2.13.18 (1034) and Scala.js (991); yaml-test-suite 402/402; `CorpusBenchSuite` 9/9. All pass.
- `perf/gate.sh --profile gate`: PASS. The full gate profile ran on E8 only.
- Fuzzing against `5986e81` (E1): 1.5 million inputs, no difference in events, nodes or errors. The fuzzer is now in `hillclimb/fuzz/`.
- Skipped as instructed: a last gate run and the 3-round measurement. The checkpoint after E23 ran on this same code.

## Rejected

Patches are in `hillclimb/rejected/`.

| Experiment | JVM | Native | Why |
|---|---|---|---|
| E14 compose while parsing (5 rounds) | +9.57% | +3.24% | Native events -2.3%; accepted later as E23 |
| E15 tokens in arrays (5 rounds) | +1.75% | +12.17% | JVM events up to 4.5% slower; accepted later within E22 |
| E10 one range for the key and the value token (5 rounds) | +3.02% | +0.78% | Native events cgmes-dynamics 7.5% slower. It was slower in all three runs so far, so this is not noise. E22 removes these ranges anyway |
| E17 no `Option` around the range of an event (5 rounds) | +1.77% | +1.02% | no clear gain |
| E18 quicker duplicate-key check for small mappings | +0.13% | -0.02% | no gain |
| E19 one array for the entries of all open mappings (5 rounds) | +0.26% | +2.04% | no clear gain, although nodes allocate 5-7% less |
| E20 reuse the token of a repeated short scalar | -5.27% | -13.55% | the look-up costs more than the allocation it saves |

## Public API

- `Tokenizer` (`org.virtuslab.yaml.internal.load.reader`) has three new abstract `private[yaml]` members, from E22: `peekKind`, `headRange` and `skipToken`. Calling a tokenizer works as before, but **a class outside the library that implements this trait no longer compiles**. The trait is in an `internal` package and the repository has no other implementation. If it should stay open to others, the three can get default implementations.
- Nothing else public changed in round 3b. From round 3a, `Range` is no longer a case class.

## Open ideas

- **E12** (`open/`): find the next token without the general white space loop. Not measured, and may need rebasing.
- **E21** (`open/`): reuse the event of a repeated scalar. It needs E20, so it can be dropped.
- Profile again: the last profile is from before E13.
- Find out why 28-32% less allocation in E22 did not make events faster on the JVM.
- Repeat the 40 short forks, to see whether E22 removed the slow ones.
- Make the `pos` option of a `ScalarNode` on demand (not written).
- Repeat the comparison on Apple Silicon.
