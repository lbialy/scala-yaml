# Hill climb log (round 3)

Box: 8 vCPU AMD EPYC-Milan (KVM), Temurin 21.0.13.1, Scala Native 0.5.14 (immix, release-full).
"Score" is the geometric mean of the six `CorpusBench` throughput ratios (`hillclimb/score.py <ab.sh output dir>`).

## Summary

| Experiment | Verdict | JVM score | Native score |
|---|---|---|---|
| E1 skip runs of indentation spaces | ACCEPTED 5986e81 | -0.27% | +7.48% |
| E2 split the input into lines only when an error message needs them | ACCEPTED 9957e88 | +12.85% | +10.35% |
| E3 store the positions of a range as numbers in one object | ACCEPTED 1141f80 | +6.08% | +13.56% |
| E4 cut single-line plain scalars out of the input without a builder | ACCEPTED e14c047 | +14.26% | +9.11% |
| E5 scan plain scalars in one loop with a local cursor | REJECTED | -1.72% | -4.75% |
| E6 number the parser productions and drop the tuple per node | ACCEPTED 2ea6f47 | +11.08% | +7.60% |
| E7 give the scanner a plain array queue for its tokens | ACCEPTED 43de161 | +2.79% | +3.44% |
| E8 copy runs of characters in quoted scalars | ACCEPTED 19d4dc1 | +7.81% | +3.40% |
| E9 split scanTokens into a method per kind of token | REJECTED | +2.55% | -1.03% |
| E10 share one range between the key and the value token of an entry | REJECTED | +2.15% | +4.07% |
| E11 allocate nothing for an escape sequence that is valid | REJECTED | -0.40% | +0.56% |
| E13 look back from the '#' instead of ahead from every space (from open/) | ACCEPTED f302c55 | +7.11% | +9.77% |
| E14 compose the events while they are parsed (from open/) | REJECTED | +9.57% | +3.24% |
| E15 keep the scanned tokens as kinds and positions, without an object each (from open/) | REJECTED | +1.75% | +12.17% |
| E10 share one range between the key and the value token of an entry, measured again | REJECTED | +3.02% | +0.78% |
| E22 keep the scanned tokens in arrays, and scan each kind of token in a method of its own | ACCEPTED 2207d9e | +4.24% | +6.93% |
| E16 scan a plain block key together with its ':' (from open/) | ACCEPTED 192130e | +10.30% | +11.75% |
| E23 compose while parsing, on top of E22 | ACCEPTED 0087916 | +4.65% | +4.35% |
| E17 give an event its range without an Option (from open/) | REJECTED | +1.77% | +1.02% |
| E18 tell the keys of a small mapping apart by length and two characters (from open/) | REJECTED | +0.13% | -0.02% |
| E19 collect the entries of all open mappings in one array (from open/) | REJECTED | +0.26% | +2.04% |
| E20 reuse the token of a short plain scalar that came before (from open/) | REJECTED | -5.27% | -13.55% |

### Position against the targets

Reference: `1778aced` (before batch 1). It builds with this harness on both platforms.

| Branch at | JVM score | Native score |
|---|---|---|
| start (E1, 5986e81), 2 rounds | +10.65% | +11.39% |
| E7 (43de161), 2 rounds | +67.73% (+74 / +60 / +53 / +59 / +84 / +79) | +76.50% (+72 / +88 / +57 / +68 / +91 / +87) |
| E23 (0087916), 2 rounds | +123.96% (+101 / +97 / +107 / +110 / +163 / +178) | +137.15% (+118 / +135 / +124 / +109 / +155 / +191) |

In brackets: events core / dynamics / TC57, node core / dynamics / TC57, in percent.

Per benchmark at the start (throughput; B/op):

| Benchmark | JVM | JVM B/op | Native | Native B/op |
|---|---|---|---|---|
| events cgmes-core | +12.08% | -3.94% | +13.09% | -3.66% |
| events cgmes-dynamics | +19.31% | -5.25% | +7.11% | -3.79% |
| events TC57CIM | +7.77% | -4.75% | +7.09% | -3.12% |
| node cgmes-core | +4.62% | -4.51% | +10.86% | -8.26% |
| node cgmes-dynamics | +12.03% | -11.09% | +17.87% | -10.17% |
| node TC57CIM | +8.66% | -10.76% | +12.69% | -9.24% |

On this box the branch is therefore already ahead of the old scores; the deficit seen on Apple Silicon does not show here.

### Noise (A/A, 3 rounds, HEAD against itself)

- JVM: score -0.93% (per round -0.48, +0.20, -2.50); largest |delta| 4.19% (node cgmes-core, "B slower"), the others at most 1.31%.
- Native: score -2.35% (per round -2.40, -2.09, -2.54); largest |delta| 4.37% (events cgmes-core, "B slower"). The two binaries
  are byte-identical (same md5) and the bias repeats in every round, so it belongs to the copy of the file, not to drift
  (probably the physical pages it landed on). **More rounds do not remove it**; a new `ab.sh` run copies the binaries again.
  A Native score within about ±2.5% is therefore not evidence by itself, whatever the per-benchmark verdicts say.

## Session start

- Branch at 5986e81. `sbt benchmarkNative/nativeLink` works with the library from `~/.ivy2/local`.
- Green: scalafmtCheckAll, core/test 1099, coreNative/test 1056, yaml-test-suite 402/402 (0 differ/rejected/accepted/crash), CorpusBenchSuite 9/9.

## E1 — Skip runs of indentation spaces at once — ACCEPTED 5986e81
Hypothesis: (maintainer's experiment) indentation is consumed one character at a time through `peek`/`advance`; a tight scan is cheaper.
Change: `skipSpaces()` in `Tokenizer.scala`, used by `skipUntilNextToken` and `foldFlowBreak`.
JVM:    score -0.27%; events core +1.47, dynamics -0.15, TC57 -2.30; node core -0.36, dynamics +0.90, TC57 -1.15 (all overlap); B/op unchanged
Native: score +7.48%; events core +7.54, dynamics +7.10, TC57 +7.76; node core +8.55, dynamics +9.40, TC57 +4.59 (all B faster); B/op unchanged
Tests: pass
Notes: neutral on the JVM here (the laptop's +4-7% does not reproduce on this box), a clear win on Native, about three times the A/A bias.

## E2 — Split the input into lines only when an error message needs them — ACCEPTED 9957e88
Hypothesis: `StringReader.splitLines` is 9% of the events time in the maintainer's profile and allocates a String per line; only error messages read the lines.
Change: `Range.scala` (a hand-written class instead of a case class: `input` is a lazy view, `InputLines`), `Reader.scala`, new `RangeSuite`, one sentence of `PARSER.md`.
Public API: `Range` is no longer a case class. `apply`, `new` (with the default `end`), `unapply`, `copy`, `equals`, `hashCode`, `toString`, `productElement*` are kept, so sources that use it still compile. Lost: `Mirror.Of[Range]` (Scala 3) and the companion as a function value (`Range.tupled`).
JVM:    score +12.85%; events core +24.41% (faster, B/op -11.37%); events dynamics +13.54% (faster, B/op -11.35%); events TC57 +12.19% (faster, B/op -10.95%); node core +11.82% (faster, B/op -10.17%); node dynamics +9.16% (faster, B/op -10.22%); node TC57 +6.79% (faster, B/op -9.83%)
Native: score +10.35%; events core +7.38% (faster, B/op -4.94%); events dynamics +21.37% (faster, B/op -4.95%); events TC57 +5.66% (overlap, B/op -4.60%); node core +9.73% (faster, B/op -4.22%); node dynamics +6.40% (overlap, B/op -4.26%); node TC57 +12.33% (faster, B/op -3.95%)
Tests: pass (new `RangeSuite`)
Notes: the biggest single item of the profile, and it was pure waste. Memory held by a parsed document drops as well (no second copy of the lines).

## E3 — Store the positions of a range as numbers in one object — ACCEPTED 1141f80
Hypothesis: `in.range` allocates a `Position` and a `Range` per token; a scalar token costs five objects (112 bytes on the JVM) for its range alone, which one object of 40 bytes can hold.
Change: `Range.scala` (six `Int` fields; `start` and `end` are now computed), `Reader.scala` (`rangeAt`, `rangeFrom`), `TokenizerContext.scala` (the simple key table stores offset, line and column), `Tokenizer.scala`, `Composer.scala` (`blockColumn`).
JVM:    score +6.08%; events core +3.52% (overlap, B/op -13.36%); events dynamics +4.14% (faster, B/op -14.51%); events TC57 +3.02% (faster, B/op -14.18%); node core +8.32% (faster, B/op -11.78%); node dynamics +8.78% (faster, B/op -12.90%); node TC57 +8.88% (faster, B/op -12.57%)
Native: score +13.56%; events core +10.58% (faster, B/op -16.70%); events dynamics +8.01% (faster, B/op -18.01%); events TC57 +28.60% (faster, B/op -18.02%); node core +11.84% (faster, B/op -14.16%); node dynamics +16.90% (faster, B/op -15.39%); node TC57 +6.82% (faster, B/op -15.38%)
Tests: pass; differential fuzzing against 5986e81 (400,000 mutated yaml-test-suite inputs; events, nodes, errors and positions, comments on and off): 0 differences
Notes: no public change beyond E2: `start` and `end` have the same types, they were `val`s and are `def`s. From here on every experiment is also fuzzed against the branch start.

## E4 — Cut single-line plain scalars out of the input without a builder — ACCEPTED e14c047
Hypothesis: nearly every plain value ends at a line break, and took the multi-line path: builder, copy, fold (append a space), `toString`, `trim` (copy again). Looking past the break first needs one `substring`.
Change: `Tokenizer.scala`: `scanPlainScalar`, `continuesPlain`, `trimmedEnd`, `skipPlainLine` as methods of their own instead of closures in `scanTokens`; `foldFlowBreak` split into `skipFlowBreak` (consume, count empty lines) and the append.
JVM:    score +14.26%; events core +10.79% (faster, B/op -13.85%); events dynamics +11.24% (faster, B/op -13.45%); events TC57 +7.35% (faster, B/op -14.49%); node core +9.95% (faster, B/op -12.00%); node dynamics +26.78% (faster, B/op -11.73%); node TC57 +20.69% (faster, B/op -12.61%)
Native: score +9.11%; events core +6.76% (faster, B/op -10.82%); events dynamics +9.08% (faster, B/op -10.03%); events TC57 -1.02% (overlap, B/op -11.99%); node core +8.52% (faster, B/op -8.91%); node dynamics +6.70% (faster, B/op -8.31%); node TC57 +26.39% (faster, B/op -9.92%)
Tests: pass; fuzzing against 5986e81 (1.5M inputs): 0 differences
Notes: also makes `scanTokens` smaller, which was a hint of the brief.

## E5 — Scan plain scalars in one loop with a local cursor — REJECTED
Hypothesis: `skipLine` is 20% of events in the maintainer's profile. Its slow path (peek, ten conditions, `skipCharacter`) runs at the start of each scalar and after each inner `:`, and the fast path tests a space first though letters are far more common.
Change: `Tokenizer.scala`, `skipPlainLine`: one loop over the input with the position in a local, letters first; only characters outside ASCII and control characters go through the reader, which checks them.
JVM:    score -1.72%; events core -6.97% (overlap, B/op +0.00%); events dynamics -1.82% (overlap, B/op +0.00%); events TC57 +0.42% (overlap, B/op -0.00%); node core -6.10% (overlap, B/op +0.00%); node dynamics +2.03% (overlap, B/op -0.00%); node TC57 +2.55% (overlap, B/op -0.00%)
Native: score -4.75%; events core -6.31% (slower, B/op +0.00%); events dynamics -4.69% (slower, B/op +0.00%); events TC57 -4.35% (slower, B/op +0.00%); node core -6.73% (slower, B/op +0.00%); node dynamics -1.61% (overlap, B/op +0.00%); node TC57 -4.72% (slower, B/op +0.00%)
Tests: pass; fuzzing against 5986e81 (1.5M inputs): 0 differences
Notes: slower on both. The old fast path tests one condition that every ordinary character shares; this loop splits letters, digits and punctuation, and spaces into branches of their own, which text mixes at random, so the likely cost is branch mispredictions. A next form should keep one predicate for all ordinary characters.

## E6 — Number the parser productions and drop the tuple per node — ACCEPTED 2ea6f47
Hypothesis: `getNextEventImpl` is an `eq` chain over 25 objects, `checkedEvent` type-tests every event for the nesting depth, and `parseNodeAttributes` allocates a tuple per node, all for each event.
Change: `ParserImpl.scala`: productions are `Int` constants on an array stack, dispatched by a `switch`; `push(X); getNextEventImpl()` became a direct call of X; anchors and tags have a method of their own (`parseNodeWithProperties`); the depth is counted in `openCollection`/`endCollection`.
JVM:    score +11.08%; events core +13.00% (faster, B/op -6.58%); events dynamics +6.22% (faster, B/op -6.71%); events TC57 +9.79% (faster, B/op -6.76%); node core +11.31% (faster, B/op -5.58%); node dynamics +15.11% (faster, B/op -5.74%); node TC57 +11.24% (faster, B/op -5.76%)
Native: score +7.60%; events core +9.05% (faster, B/op -7.58%); events dynamics +3.66% (faster, B/op -7.77%); events TC57 +5.48% (faster, B/op -7.84%); node core +8.95% (faster, B/op -6.11%); node dynamics +15.49% (faster, B/op -6.31%); node TC57 +3.42% (faster, B/op -6.34%)
Tests: pass; fuzzing against 5986e81 (1.5M inputs): 0 differences
Notes: -

## E7 — Give the scanner a plain array queue for its tokens — ACCEPTED 43de161
Hypothesis: every token goes through `mutable.ArrayDeque` (append, insert, apply, removeHead with index masks and bounds checks), and `needMoreTokens` runs for each look at a token, not once per token.
Change: new `TokenQueue.scala` (with `TokenQueueSuite`, a model test on random operations); `Tokenizer.scala` caches the head (`ready`) until `popToken`; `TokenizerContext.scala`.
JVM:    score +2.79%; events core +4.17% (overlap, B/op -0.00%); events dynamics +6.47% (faster, B/op -0.00%); events TC57 +2.10% (overlap, B/op -0.00%); node core +1.65% (overlap, B/op -0.00%); node dynamics +0.31% (overlap, B/op -0.00%); node TC57 +2.14% (overlap, B/op -0.00%)
Native: score +3.44%; events core +3.71% (faster, B/op -1.02%); events dynamics +10.09% (faster, B/op -0.76%); events TC57 +1.35% (overlap, B/op -0.83%); node core +1.09% (faster, B/op -0.81%); node dynamics +3.80% (faster, B/op -0.61%); node TC57 +0.86% (overlap, B/op -0.66%)
Tests: pass; fuzzing against 5986e81 (1.5M inputs): 0 differences
Notes: -

## Checkpoint after E7 (6 accepted)
`sbt '++2.13.18 core/test' coreJS/test`: pass (1019 and 976 tests). `perf/gate.sh --profile gate`: PASS (295 s). Position against the targets: JVM +67.73%, Native +76.50%.

## E8 — Copy runs of characters in quoted scalars — ACCEPTED 19d4dc1
Hypothesis: the descriptions of the corpus are long double-quoted scalars, and every character costs a `peek`, a newline test, an `advance` with a printable test and a builder append.
Change: `Tokenizer.scala`: `scanDoubleQuoted`, `scanSingleQuoted`, `quotedRunEnd` and `appendQuotedRun` replace the two closures in `scanTokens`.
JVM:    score +7.81%; events core +15.96% (faster, B/op -0.38%); events dynamics -4.52% (overlap, B/op -0.27%); events TC57 +11.53% (faster, B/op -0.26%); node core +12.62% (faster, B/op -0.27%); node dynamics +2.79% (overlap, B/op -0.23%); node TC57 +9.87% (faster, B/op -0.27%)
Native: score +3.40%; events core +6.06% (faster, B/op +0.03%); events dynamics +3.89% (faster, B/op -0.19%); events TC57 +3.38% (faster, B/op -0.39%); node core +6.01% (faster, B/op +0.02%); node dynamics +0.06% (overlap, B/op -0.15%); node TC57 +1.14% (overlap, B/op -0.31%)
Tests: pass; fuzzing against 5986e81 (1.5M inputs): 0 differences
Notes: also takes two more cases out of `scanTokens`.

## E9 — Split scanTokens into a method per kind of token — REJECTED
Hypothesis: `scanTokens` is one huge method, which C2 compiles as a whole and inlines badly; the composer gained 14-19% from the same split.
Change: `Tokenizer.scala`: `scanValueIndicator`, `scanKeyIndicator`, `scanSequenceIndicator`, `scanDocumentEnd`, `scanDirective` and `appendPlainScalar` moved out of `scanTokens`, unchanged.
JVM:    score +2.55%; events core -3.03% (overlap, B/op +0.04%); events dynamics +6.22% (overlap, B/op -0.33%); events TC57 +3.54% (faster, B/op -0.04%); node core +1.41% (overlap, B/op -0.03%); node dynamics +3.15% (overlap, B/op -0.14%); node TC57 +4.22% (overlap, B/op -0.09%)
Native: score -1.03%; events core -1.64% (overlap, B/op +0.00%); events dynamics -2.18% (overlap, B/op +0.00%); events TC57 -0.96% (overlap, B/op +0.00%); node core -0.35% (overlap, B/op +0.00%); node dynamics -0.75% (overlap, B/op +0.00%); node TC57 -0.31% (overlap, B/op +0.00%)
Tests: pass; fuzzing against 5986e81 (1.5M inputs): 0 differences
Notes: code movement only. Borderline in 3 rounds (JVM +3.28%, Native -1.06%), so measured again with 5 rounds; decided on that run: Native is below the -0.5% limit, and on the JVM only one benchmark is clearly faster.

## E10 — Share one range between the key and the value token of an entry — REJECTED
Hypothesis: every mapping entry allocates two equal `Range`s (40 bytes each on the JVM), for `MappingKey` and `MappingValue`.
Change: `Tokenizer.scala`, `scanValueIndicator`.
JVM:    score +2.15%; events core +1.45% (overlap, B/op -5.89%); events dynamics +2.18% (overlap, B/op -5.94%); events TC57 +1.79% (overlap, B/op -6.06%); node core +1.43% (overlap, B/op -4.94%); node dynamics +1.53% (overlap, B/op -5.02%); node TC57 +4.53% (faster, B/op -5.10%)
Native: score +4.07%; events core +2.38% (overlap, B/op -6.21%); events dynamics -5.74% (slower, B/op -6.38%); events TC57 +14.76% (faster, B/op -6.46%); node core +2.73% (overlap, B/op -4.92%); node dynamics -0.96% (overlap, B/op -5.09%); node TC57 +12.74% (faster, B/op -5.12%)
Tests: pass; fuzzing against 5986e81 (1.5M inputs): 0 differences
Notes: rejected for one benchmark, Native events cgmes-dynamics, which is slower in both runs although it allocates 6% less; everything else is even or faster. The other corpus files gain 12-15% on Native, so this looks like a change of code or heap layout rather than more work, but the rule is the rule. E15 removes these ranges in another way.
First run, 3 rounds: JVM +3.08%, Native +4.45% (native CorpusBench.fromStringToEvents, name=cgmes-dynamics.yml slower 0.9550664130706421); measured again with 5 rounds, which decides.

## E11 — Allocate nothing for an escape sequence that is valid — REJECTED
Hypothesis: the corpus has an escape on nearly every line of its double-quoted descriptions (`\u2019`, `\r\n`, `\ `), and each allocates a `Range`.
Change: `Tokenizer.scala`: `readEscape` moves the cursor after its checks; `hexEscape` replaces the local function.
JVM:    score -0.40%; events core +0.32% (overlap, B/op -0.28%); events dynamics -2.23% (overlap, B/op -0.02%); events TC57 +1.18% (overlap, B/op -0.82%); node core -2.19% (overlap, B/op -0.13%); node dynamics +0.19% (overlap, B/op -0.13%); node TC57 +0.40% (overlap, B/op -0.74%)
Native: score +0.56%; events core +0.81% (overlap, B/op -0.00%); events dynamics +0.43% (overlap, B/op -0.00%); events TC57 -1.18% (overlap, B/op +0.00%); node core +0.33% (overlap, B/op -0.00%); node dynamics +1.47% (overlap, B/op -0.00%); node TC57 +1.54% (overlap, B/op -0.00%)
Tests: pass; fuzzing against 5986e81 (1.5M inputs): 0 differences
Notes: rejected because no benchmark is clearly faster on either platform. The last experiment: the maintainer asked to stop while it was measured.

## Stopped after E11 (7 accepted, 4 rejected)
The maintainer asked to stop. `sbt '++2.13.18 core/test' coreJS/test`: pass (1019 and 976 tests). The gate and the 3-round measurement of the targets were skipped as told; the last ones are those of the checkpoint after E7. E12 to E21 are unmeasured patches in `hillclimb/open/`. Summary: `hillclimb/REPORT.md`.

# Round 3b

Session start (2026-12-23): full benchmarks and full gate of the E8 code: JVM +71.31%, Native +74.83% against 1778aced, gate PASS (`BENCH-FULL.md`). The fuzzer was lost with `/tmp`; it is now `hillclimb/fuzz/` (0 differences in 1.5M inputs against 5986e81; against 9e68cbc, which lacks later features, it reports differences at once, as it should).

## Profile note before E13: slow JVM forks
`BENCH-FULL.md` has one fork of events cgmes-dynamics at half speed (114 ops/s against about 240). 40 short forks (5+2 iterations, with C2 compilation logs) gave 37 at 235-251 ops/s and three at 198, 229 and 230.
- Those three are exactly the forks whose final compilation of `scanTokens` is 47-56 KB; the other 37 have 28-30 KB.
- In the 198 fork C2 inlined `scanPlainScalar` into `scanTokens` (2,150 bytes of bytecode by itself), reached `DesiredMethodLimit`, and left the calls behind it, such as `appendKeyToken`, `rangeFrom` and `Token.<init>`, as real calls. In the fast fork examined, `scanPlainScalar` was already compiled on its own and stayed a call.
- The half-speed case did not come up in 40 forks, so that the same mechanism explains it is likely but not shown.
- Consequence: a JVM round is one fork and has roughly a 1 in 13 chance of being 5-20% slow. A smaller `scanTokens` should remove this. E9 was such a split (JVM +2.55%, rejected for Native -1.03%, which is below the Native noise); a variant is worth another try after E13 to E16, which change the same methods.

## E13 — Look back from the '#' instead of ahead from every space (from open/) — ACCEPTED f302c55
Hypothesis: `perf annotate` on Native puts 20% of `skipLine` (the hottest function, 15% of node time) on the branch after the space test and its look-ahead: text has a space every five characters or so, at random. A test shared by all ordinary characters, the space included, has nothing to mispredict.
Change: `Tokenizer.scala`, `skipPlainLine`: one inner loop with a single predicate; `:`, `#`, tabs, flow indicators and characters outside ASCII are handled where it stops, on a local position.
JVM:    score +7.11%; events core +1.60% (faster, B/op -0.00%); events dynamics +6.83% (faster, B/op -0.08%); events TC57 +7.89% (faster, B/op -0.07%); node core +5.27% (overlap, B/op -0.00%); node dynamics +10.64% (faster, B/op -0.14%); node TC57 +10.74% (faster, B/op -0.09%)
Native: score +9.77%; events core +12.46% (faster, B/op -0.00%); events dynamics +10.37% (faster, B/op -0.00%); events TC57 +9.10% (faster, B/op -0.00%); node core +10.96% (faster, B/op -0.00%); node dynamics +8.38% (faster, B/op -0.00%); node TC57 +7.40% (faster, B/op -0.00%)
Tests: pass (suite totals 2/1103/1060/9; yaml-test-suite 402/402); fuzzing against 5986e81: 1500000 inputs, 559478 valid, 0 differences
Notes: the second form of the rejected E5, which split the ordinary characters over several branches.
First run, 3 rounds: JVM +3.69%, Native +9.56% (jvm CorpusBench.fromStringToNode, name=TC57CIM.yml slower 0.9549666875301613); measured again with 5 rounds, which decides.

## E14 — Compose the events while they are parsed (from open/) — REJECTED
Hypothesis: half of `composeNode` on Native (7.7% of node time) is spent loading the kind of the next event, which has left the cache by the time composing starts; the list also keeps every event alive, which the collectors have to trace or copy.
Change: new `EventSource.scala` (`FromList` for the public entry points, `FromParser` for `parseYaml`), `Composer.scala` (reads through it), `ParserImpl.nextEventOrNull`, `Yaml.scala`. `MultipleDocuments.KeepLast` and `parseManyYamls` still build the list.
JVM:    score +9.57%; events core +3.44% (overlap, B/op -0.08%); events dynamics +1.95% (overlap, B/op -0.08%); events TC57 -0.41% (overlap, B/op +0.00%); node core +5.02% (faster, B/op -6.75%); node dynamics +17.95% (faster, B/op -6.84%); node TC57 +33.02% (faster, B/op -6.86%)
Native: score +3.24%; events core -2.25% (slower, B/op +0.00%); events dynamics -2.39% (slower, B/op +0.00%); events TC57 -2.27% (overlap, B/op +0.00%); node core -0.40% (overlap, B/op -7.50%); node dynamics +3.30% (overlap, B/op -7.44%); node TC57 +26.24% (faster, B/op -7.62%)
Tests: pass (suite totals 2/1109/1066/9; yaml-test-suite 402/402); fuzzing against 5986e81: 1500000 inputs, 558717 valid, 0 differences
Notes: only the node benchmarks can gain; events are untouched.
First run, 3 rounds: JVM +9.43%, Native +2.73% (native CorpusBench.fromStringToEvents, name=cgmes-core.yml slower 0.9729631126220654, native CorpusBench.fromStringToEvents, name=cgmes-dynamics.yml slower 0.96954918282027); measured again with 5 rounds, which decides.
Rejected because: native CorpusBench.fromStringToEvents, name=cgmes-core.yml slower 0.9775057537397442, native CorpusBench.fromStringToEvents, name=cgmes-dynamics.yml slower 0.976107282973634, no clear win.

## E15 — Keep the scanned tokens as kinds and positions, without an object each (from open/) — REJECTED
Hypothesis: a mapping entry takes four tokens for two events: 4 x 24 bytes of `Token`, and a 40-byte range for the key and the value indicator that nothing reads.
Change: `TokenQueue.scala` (parallel arrays), `Tokenizer.scala` (`peekKind`, `headRange`, `skipToken`), `TokenizerContext.scala` (`closeBlocks` and `appendDocumentMarker` replace the `List[Token]` builders), `ParserImpl.scala` (takes kinds instead of tokens), `TokenQueueSuite`.
JVM:    score +1.75%; events core -3.46% (slower, B/op -27.89%); events dynamics -0.78% (overlap, B/op -27.98%); events TC57 -4.49% (slower, B/op -28.38%); node core +0.36% (overlap, B/op -23.42%); node dynamics +9.07% (faster, B/op -23.53%); node TC57 +10.77% (faster, B/op -23.89%)
Native: score +12.17%; events core +9.16% (faster, B/op -31.34%); events dynamics +4.85% (overlap, B/op -31.41%); events TC57 +19.94% (faster, B/op -32.13%); node core +7.12% (faster, B/op -24.81%); node dynamics +7.69% (overlap, B/op -25.07%); node TC57 +25.81% (faster, B/op -25.49%)
Tests: pass (suite totals 2/1103/1060/9; yaml-test-suite 402/402); fuzzing against 5986e81: 1500000 inputs, 559296 valid, 0 differences
Notes: -
First run, 3 rounds: JVM +2.00%, Native +12.86% (jvm CorpusBench.fromStringToEvents, name=cgmes-core.yml slower 0.9452421237699671, jvm CorpusBench.fromStringToEvents, name=cgmes-dynamics.yml slower 0.9691298641252046, jvm CorpusBench.fromStringToEvents, name=TC57CIM.yml slower 0.9673954401663563); measured again with 5 rounds, which decides.
Rejected because: jvm CorpusBench.fromStringToEvents, name=cgmes-core.yml slower 0.9653897354798026, jvm CorpusBench.fromStringToEvents, name=TC57CIM.yml slower 0.9550821989517251.

## E10 — Share one range between the key and the value token of an entry, measured again — REJECTED
Hypothesis: every mapping entry allocates two equal `Range`s (40 bytes each on the JVM), for `MappingKey` and `MappingValue`. The second measurement of E10, asked for by the maintainer: in round 3a its only failure was Native events cgmes-dynamics at -5.74%, close to the Native noise.
Change: `Tokenizer.scala`, `scanValueIndicator`; the patch of the first E10, now on top of E13.
JVM:    score +3.02%; events core +2.85% (faster, B/op -5.89%); events dynamics +2.44% (faster, B/op -6.11%); events TC57 +2.95% (faster, B/op -6.10%); node core -0.88% (overlap, B/op -4.91%); node dynamics +7.94% (overlap, B/op -5.37%); node TC57 +2.99% (overlap, B/op -5.08%)
Native: score +0.78%; events core +0.10% (overlap, B/op -6.21%); events dynamics -7.49% (slower, B/op -6.38%); events TC57 +5.88% (faster, B/op -6.46%); node core -0.54% (overlap, B/op -4.92%); node dynamics +0.11% (overlap, B/op -5.09%); node TC57 +7.35% (faster, B/op -5.12%)
Tests: pass (suite totals 2/1103/1060/9; yaml-test-suite 402/402); fuzzing against 5986e81: 1500000 inputs, 560297 valid, 0 differences
Notes: measured with 5 rounds from the start.
Rejected because: native CorpusBench.fromStringToEvents, name=cgmes-dynamics.yml slower 0.9250629443278849.
The one slower benchmark was slower in all three runs of round 3a and 3b (-4.5%, -5.7%, -7.5%), so it is real and not noise, although it allocates 6% less. The cause is not known; the garbage collector choosing its heap size and moments differently would fit, and was not checked.

## E22 — Keep the scanned tokens in arrays, and scan each kind of token in a method of its own — ACCEPTED 2207d9e
Hypothesis: E15 (token queue as arrays) allocates 24-32% less and gains 12% on Native, but lost 3-5% on JVM events. It makes `scanTokens` larger still, and C2 stops inlining when that method has grown too large (see the profile note before E13), so the calls for the common tokens stay calls. Together with the split of E9 the saving should show on the JVM too.
Change: E15 (`TokenQueue.scala`, `ParserImpl.scala`, `Tokenizer.scala`, `TokenizerContext.scala`, `TokenQueueSuite`) and in `Tokenizer.scala` one method each for the plain scalar, `:`, `?`, `-`, `...` and directives; the order of the checks is unchanged.
JVM:    score +4.24%; events core +2.46% (overlap, B/op -28.02%); events dynamics -1.48% (slower, B/op -27.92%); events TC57 -1.31% (overlap, B/op -28.37%); node core +2.64% (overlap, B/op -23.36%); node dynamics +7.86% (faster, B/op -23.62%); node TC57 +16.36% (faster, B/op -23.93%)
Native: score +6.93%; events core -0.93% (overlap, B/op -31.34%); events dynamics -1.81% (overlap, B/op -31.41%); events TC57 +14.64% (faster, B/op -32.13%); node core +3.46% (faster, B/op -24.81%); node dynamics +7.64% (faster, B/op -25.07%); node TC57 +20.34% (faster, B/op -25.49%)
Tests: pass (suite totals 2/1103/1060/9; yaml-test-suite 402/402); fuzzing against 5986e81: 1500000 inputs, 559011 valid, 0 differences
Notes: E15 and E9 combined; both were rejected on their own.
A close call: JVM events cgmes-dynamics is slower in all three rounds, by 1.48%, and the limit is 1.5%. The events path has not gained on the JVM from allocating 28% less.

## E16 — Scan a plain block key together with its ':' (from open/) — ACCEPTED 192130e
Hypothesis: with E15, `TokenQueue` is 13% of the events time on the JVM (async-profiler), most of it moving the scalar to make room for `MappingKey`; saving the candidate, the staleness check and `needMoreTokens` run for every key as well.
Change: `Tokenizer.scala`: `appendPlainScalar` recognises `key:` and calls `appendBlockKey`, which appends `MappingStart` (if a mapping starts), `MappingKey`, the scalar and `MappingValue`. Quoted keys, flow collections and keys with an anchor or tag before them take the general path. New `BlockKeySuite`.
JVM:    score +10.30%; events core +11.78% (faster, B/op -0.00%); events dynamics +11.88% (faster, B/op -0.00%); events TC57 +10.92% (faster, B/op -0.00%); node core +9.26% (faster, B/op -0.00%); node dynamics +11.57% (faster, B/op -0.00%); node TC57 +6.49% (faster, B/op -0.00%)
Native: score +11.75%; events core +12.63% (faster, B/op -0.00%); events dynamics +15.71% (faster, B/op -0.00%); events TC57 +15.08% (faster, B/op -0.00%); node core +9.00% (faster, B/op -0.00%); node dynamics +9.32% (faster, B/op -0.00%); node TC57 +8.99% (faster, B/op -0.00%)
Tests: pass (suite totals 2/1112/1069/9; yaml-test-suite 402/402); fuzzing against 5986e81: 1500000 inputs, 558912 valid, 0 differences
Notes: -

## E23 — Compose while parsing, on top of E22 — ACCEPTED 0087916
Hypothesis: half of `composeNode` on Native (7.7% of node time) is spent loading the kind of the next event, which has left the cache by the time composing starts; the list also keeps every event alive, which the collectors have to trace or copy.
Change: new `EventSource.scala` (`FromList` for the public entry points, `FromParser` for `parseYaml`), `Composer.scala` (reads through it), `ParserImpl.nextEventOrNull`, `Yaml.scala`. `MultipleDocuments.KeepLast` and `parseManyYamls` still build the list.
JVM:    score +4.65%; events core -0.22% (overlap, B/op -0.00%); events dynamics +1.22% (overlap, B/op -0.00%); events TC57 +2.04% (overlap, B/op -0.09%); node core +2.45% (faster, B/op -8.85%); node dynamics +6.30% (faster, B/op -8.78%); node TC57 +17.04% (faster, B/op -8.98%)
Native: score +4.35%; events core -2.05% (overlap, B/op +0.00%); events dynamics +0.15% (overlap, B/op -0.00%); events TC57 +1.67% (faster, B/op -0.00%); node core +4.66% (faster, B/op -9.97%); node dynamics +10.47% (faster, B/op -9.94%); node TC57 +11.98% (faster, B/op -10.23%)
Tests: pass (suite totals 2/1118/1075/9; yaml-test-suite 402/402); fuzzing against 5986e81: 1500000 inputs, 559609 valid, 0 differences
Notes: only the node benchmarks can gain; events are untouched.
This is E14 again on a new base. E14 gained 33% / 26% on node TC57, but was rejected for Native events -2.3%; it adds one method to the parser and does not change the code that `events` runs, and such a shift is as large as that of Native A against A (-2.35%). So the question was whether it stays on another base. This run decides; the patch is not tried a third time.

## Checkpoint after E23 (11 accepted)
`sbt '++2.13.18 core/test' coreJS/test`: pass (1034/991 tests). `perf/gate.sh --profile gate`: GATE PASS (261s). Position against the targets: JVM +123.96%, Native +137.15%.
Against the previous checkpoint (19d4dc1), 1 round, short settings:
- JVM ParsingBench +6.92% (Events docker-compose +16.8, Events geo -3.3, Node docker-compose +18.3, Node geo +0.0, Struct docker-compose +12.3, Struct geo -0.5)
- JVM ComposeBench -5.07% (Node TC57CIM -3.3, Node cgmes-core -3.8, Node cgmes-dynamics -8.0) **<-3%: to explain**
- Native ParsingBench +10.54% (Events docker-compose +25.2, Events geo +13.1, Node docker-compose +17.5, Node geo +2.8, Struct docker-compose +11.2, Struct geo -4.1)
- Native ComposeBench +23.30% (Node TC57CIM +34.1, Node cgmes-core -6.8, Node cgmes-dynamics +50.0)

## E17 — Give an event its range without an Option (from open/) — REJECTED
Hypothesis: 16 bytes per event for a `Some` that only scalar nodes need.
Change: `Event.scala` (internal: `Event(kind, range)`, `pos` computed), `ParserImpl.scala`, `Composer.scala`.
JVM:    score +1.77%; events core +2.65% (faster, B/op -7.48%); events dynamics +0.52% (overlap, B/op -7.34%); events TC57 +5.28% (faster, B/op -7.56%); node core +1.59% (overlap, B/op -1.62%); node dynamics +0.77% (overlap, B/op -1.13%); node TC57 -0.11% (overlap, B/op -1.36%)
Native: score +1.02%; events core +2.73% (overlap, B/op -6.90%); events dynamics +0.97% (overlap, B/op -6.80%); events TC57 -1.36% (overlap, B/op -7.08%); node core +3.19% (faster, B/op -1.39%); node dynamics +1.95% (overlap, B/op -0.97%); node TC57 -1.25% (overlap, B/op -1.18%)
Tests: pass (suite totals 2/1118/1075/9; yaml-test-suite 402/402); fuzzing against 5986e81: 1500000 inputs, 559963 valid, 0 differences
Notes: mostly for the events benchmarks, the node benchmarks save it for start and end events only.
First run, 3 rounds: JVM +1.56%, Native +2.15% (no clear win); measured again with 5 rounds, which decides.
Rejected because: no clear win.

## E18 — Tell the keys of a small mapping apart by length and two characters (from open/) — REJECTED
Hypothesis: `firstDuplicate` is 4.5% of node time on the JVM: a mapping of six entries takes 15 string comparisons.
Change: `OrderedNodeMap.scala`, `differAtAGlance`; new `SmallMappingSuite`.
JVM:    score +0.13%; events core -1.63% (slower, B/op +0.00%); events dynamics -1.33% (overlap, B/op +0.00%); events TC57 +1.58% (faster, B/op -0.00%); node core +0.35% (overlap, B/op +0.00%); node dynamics -0.66% (overlap, B/op +0.00%); node TC57 +2.51% (overlap, B/op -0.00%)
Native: score -0.02%; events core +0.03% (overlap, B/op -0.00%); events dynamics +0.34% (overlap, B/op -0.00%); events TC57 -1.40% (overlap, B/op +0.00%); node core +0.07% (overlap, B/op -0.00%); node dynamics -1.28% (overlap, B/op +0.00%); node TC57 +2.16% (overlap, B/op -0.00%)
Tests: pass (suite totals 2/1125/1082/9; yaml-test-suite 402/402); fuzzing against 5986e81: 1500000 inputs, 559265 valid, 0 differences
Notes: equal keys always get the same bit, so a duplicate can never be missed.
Rejected because: jvm CorpusBench.fromStringToEvents, name=cgmes-core.yml slower 0.983746812634532, no clear win.

## JVM ComposeBench -5.07% at the checkpoint after E23, explained
It is real for two files and comes from E23 (compose while parsing). ComposeBench on the JVM, 3 rounds, HEAD against 192130e (the commit before E23): core -7.49% (slower), dynamics -8.42% (slower), TC57 +4.88% (overlap); allocation unchanged. Against 19d4dc1: core -5.59%, dynamics -10.67%, TC57 -1.35%.
- ComposeBench composes a finished `List[Event]`. The composer now reads any input through an `EventSource`, for lists `EventSource.FromList`. `parseYaml` no longer builds that list; it gains 2-17% on the JVM. The loss is for callers of `ComposerImpl.fromEvents` and, by the same path, `parseManyYamls` and `MultipleDocuments.KeepLast`, whose time is mostly parsing.
- C2 inlines `FromList.next` completely, and two rewrites changed nothing: an abstract class instead of the trait (-6.5% / -8.4%), and one pattern match instead of `isEmpty`/`head`/`tail` (-8.5% / -6.7%); neither is kept. The compilation logs show the methods around the loop, such as `endMapping`, inlined differently from run to run on both sides, so the best guess is a different layout of the compiled loop, not extra work. That is not proven.
- Native composes lists 23% faster than at the last checkpoint (1 round).

## E19 — Collect the entries of all open mappings in one array (from open/) — REJECTED
Hypothesis: a mapping of five entries allocates a builder, an array of 8, one of 16 and one of 10 references; only the last is kept.
Change: `OrderedNodeMap.Builder` (`open`/`close`, entries of the current mapping at the top of a shared array; `keepLast` works in place), `Composer.scala`.
JVM:    score +0.26%; events core -0.05% (overlap, B/op -0.00%); events dynamics -2.70% (overlap, B/op +0.00%); events TC57 -0.65% (overlap, B/op +0.00%); node core +2.20% (overlap, B/op -4.99%); node dynamics +2.54% (overlap, B/op -5.16%); node TC57 +0.34% (overlap, B/op -5.04%)
Native: score +2.04%; events core +0.03% (overlap, B/op -0.00%); events dynamics +1.84% (overlap, B/op -0.00%); events TC57 -0.22% (overlap, B/op +0.00%); node core +4.27% (overlap, B/op -7.02%); node dynamics +3.83% (overlap, B/op -7.51%); node TC57 +2.55% (overlap, B/op -7.29%)
Tests: pass (suite totals 2/1118/1075/9; yaml-test-suite 402/402); fuzzing against 5986e81: 1500000 inputs, 559484 valid, 0 differences
Notes: only the node benchmarks can gain. The patch in open/ was built on E17 and E18, both rejected; this one is the same change without them.
First run, 3 rounds: JVM +0.95%, Native +1.59% (no clear win); measured again with 5 rounds, which decides.
Rejected because: no clear win.

## E20 — Reuse the token of a short plain scalar that came before (from open/) — REJECTED
Hypothesis: in the corpus 80-92% of the plain keys and 43-63% of the plain values occurred before; each allocates a String, a byte array and a token (about 72 bytes), and a String that is the same object makes the duplicate check and the tag resolution cheaper (cached hash).
Change: new `ScalarCache.scala` (with `ScalarCacheSuite`), used by `scanPlainScalar` in `Tokenizer.scala`.
JVM:    score -5.27%; events core -6.96% (slower, B/op -16.46%); events dynamics -5.70% (slower, B/op -20.44%); events TC57 -3.30% (slower, B/op -19.23%); node core -6.89% (slower, B/op -14.33%); node dynamics -3.78% (slower, B/op -17.89%); node TC57 -4.93% (slower, B/op -16.74%)
Native: score -13.55%; events core -13.21% (slower, B/op -12.92%); events dynamics -16.06% (slower, B/op -16.44%); events TC57 -11.76% (slower, B/op -15.38%); node core -10.07% (slower, B/op -10.37%); node dynamics -12.22% (slower, B/op -13.34%); node TC57 -17.72% (slower, B/op -12.38%)
Tests: pass (suite totals 2/1121/1078/9; yaml-test-suite 402/402); fuzzing against 5986e81: 1500000 inputs, 558581 valid, 0 differences
Notes: node values may now share String objects, which nothing can observe except by reference comparison. The fuzzer also runs inputs over 4096 characters.  The last experiment: the maintainer asked to stop while it was measured.
Rejected because: every benchmark is slower on both platforms, although 10-20% less is allocated. The look-up costs more than the short strings it saves. E21 needs this change and falls with it.

## Stopped after E20 (round 3b: 4 accepted, 7 rejected)
The maintainer asked to stop. The final code is `0087916` (E23). The checkpoint after E23 measured exactly this code: 2.13 and Scala.js tests pass, gate PASS, JVM +123.96% and Native +137.15% against 1778aced. The final gate and the 3-round measurement were skipped as told. E12 and E21 stay in `open/`, unmeasured. `PARSER.md` now says that `parseYaml` composes while it parses; that change belonged to E23. Summary: `hillclimb/REPORT.md`.

## After round 3b: the ComposeBench loss of E23, fixed (maintainer session, Apple M1 Pro)
Measured on the Mac (noisy: other load running), 3 rounds, ComposeBench. E23 (`0087916`) against `192130e`: Native -12.5% / -15.9% / -9.1% (TC57 / core / dynamics, all "B slower"), JVM -2.5% / -3.1% / -8.1%. Allocation identical, so CPU only.
- `sample` on the two Native binaries (cgmes-core): after E23 `EventSource$FromList.next` is a separate, not inlined call (~530 samples), and most of its own time is in `Object.getClass`, from `isEmpty`/`head`/`tail` called on `List` as virtual calls. Before E23 the same walk was inlined into `composeNode`. Scala Native does not inline a call through a trait with two implementations; C2 does when only one runs, which is why the JVM lost less.
- Fix: `EventSource` is one final class that branches on its source, and matches the list as `::`. Native ComposeBench against E23: +15.4% / +16.7% / +16.5%; against `192130e`: +4.6% / +5.1% / +4.4% (all "B faster"). JVM against E23: +2.2% / +0.7% / +3.6%; against `192130e`: -2.0% / -2.5% / -3.9% (all overlap). CorpusBench unchanged on both (within 1%, overlap).
