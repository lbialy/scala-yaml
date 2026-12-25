# Decode performance log (round 4)

| Experiment | Verdict | JVM score | Native score | Against START (JVM / Native) |
|---|---|---|---|---|
| D1 underscores regex | ACCEPTED 724967d | +12.2% | +50.6% | |
| D2 non-finite/boolean regex | ACCEPTED ac721da | +33.8% | +24.6% | |
| D3 forAny numbers | ACCEPTED e7a0ffc | +12.8% | +11.4% | |
| D4 forMap loop (inline) | rejected | +6.2% | +24.0% | |
| D5 forMap loop (method) | rejected | +6.6% | +21.4% | |
| D6 no PartialFunction per call | ACCEPTED 36311d1 | +11.1% | +4.0% | |
| checkpoint 1 | | | | +86.5% / +123.1% |
| D7 forMap loop, after D6 | rejected | +9.0% | +23.3% | |
| D8 sequence loop | rejected | +1.5% | +2.0% | |
| D9 cached forAny | ACCEPTED 17ec3c5 | +2.1% | +2.1% | |
| D10 tags by identity | ACCEPTED 7d48662 | +10.6% | +8.6% | |
| D11 forMap loop, after D10 | ACCEPTED e6cf9e4 | +14.9% | +30.9% | |
| D12 sequence loop, after D11 | ACCEPTED d6c9429 | +1.7% | +3.0% | |
| checkpoint 2 | | | | +148.5% / +230.1% |
| D13 cached scalar decoders | ACCEPTED 6fc3a62 | +0.6% | +0.7% | |
| D14 error messages | ACCEPTED a7e28dc | +3.3% | +1.4% | |
| D15 index loop over OrderedNodeMap | rejected | -0.6% | +8.6% | |
| D16 no Try in number decoders | ACCEPTED e673582 | -0.2% | +1.0% | |
| D17 tag identity in derivation | rejected | -0.8% | -1.8% | |
| D18 index loop in fieldNodes | rejected | -1.3% | +1.3% | |
| D19 cached ClassTags | open (STOP) | +0.3% | not measured | |
| final (3 rounds) | | | | +161.4% / +239.8% |

START = `8812db98bb13c33fa8428c83938ef56ff9797294` (tip of `origin/perf/decode-climb`).

## Session start (2026-12-25)

- First attempt was blocked: the SMH library was missing from `~/.ivy2/local`. The maintainer added it, and
  `benchmarkNative/nativeLink` then worked.
- Tools: Temurin 21.0.13.1 (Adoptium apt repository), clang 18.1.3, libgc-dev, Node 18, zip, sbt-launch 1.13.2
  from Maven Central behind a wrapper (`~/.local/bin/sbt`).
- Green check at START: all pass. The brief's one-line sbt command fails in `benchmark/testOnly`, because
  `++2.13.18` stays in effect for the commands after it, so the 2.13 test goes last.

### A/A noise (3 rounds) and starting throughput (ops/s)

| Benchmark | JVM ops/s | JVM A/A | Native ops/s | Native A/A |
|---|---|---|---|---|
| D1 underscores regex | ACCEPTED 724967d | +12.2% | +50.6% | |
| D2 non-finite/boolean regex | ACCEPTED ac721da | +33.8% | +24.6% | |
| D3 forAny numbers | ACCEPTED e7a0ffc | +12.8% | +11.4% | |
| D4 forMap loop (inline) | rejected | +6.2% | +24.0% | |
| D5 forMap loop (method) | rejected | +6.6% | +21.4% | |
| D6 no PartialFunction per call | ACCEPTED 36311d1 | +11.1% | +4.0% | |
| checkpoint 1 | | | | +86.5% / +123.1% |
| D7 forMap loop, after D6 | rejected | +9.0% | +23.3% | |
| D8 sequence loop | rejected | +1.5% | +2.0% | |
| D9 cached forAny | ACCEPTED 17ec3c5 | +2.1% | +2.1% | |
| D10 tags by identity | ACCEPTED 7d48662 | +10.6% | +8.6% | |
| D11 forMap loop, after D10 | ACCEPTED e6cf9e4 | +14.9% | +30.9% | |
| D12 sequence loop, after D11 | ACCEPTED d6c9429 | +1.7% | +3.0% | |
| checkpoint 2 | | | | +148.5% / +230.1% |
| D13 cached scalar decoders | ACCEPTED 6fc3a62 | +0.6% | +0.7% | |
| D14 error messages | ACCEPTED a7e28dc | +3.3% | +1.4% | |
| D15 index loop over OrderedNodeMap | rejected | -0.6% | +8.6% | |
| D16 no Try in number decoders | ACCEPTED e673582 | -0.2% | +1.0% | |
| D17 tag identity in derivation | rejected | -0.8% | -1.8% | |
| D18 index loop in fieldNodes | rejected | -1.3% | +1.3% | |
| D19 cached ClassTags | open (STOP) | +0.3% | not measured | |
| final (3 rounds) | | | | +161.4% / +239.8% |
| any cgmes-core | 2395 | +1.1% | 986 | +1.0% |
| any TC57CIM | 96 | +3.2% | 38.0 | -0.6% |
| any docker-compose | 103600 | +0.3% | 38090 | +0.8% |
| any geo | 1608 | +0.2% | 389 | +1.3% |
| struct docker-compose | 113300 | +0.0% | 49390 | +0.6% |
| struct geo | 3922 | -2.4% | 521 | +1.3% |
| **score** | | +0.4% | | +0.7% |

JVM B/op also moves in A/A runs (up to 1.7% on TC57CIM / cgmes-core), so a JVM B/op change under 2% on those
is noise. Parsing baselines (1 round) are in `perf/out/ab/base-{jvm,native}` on the box.

### Profile (async-profiler on the JVM, perf on Native)

- **struct geo**: Native ~39% compiling the regex in `replaceAll("_", "")`, ~21% regex matching
  (`Tag.nan` / `.inf`). JVM: `Pattern.compile`, `Matcher` and `Pattern$*.match` dominate the self time.
- **any geo**: same regex costs (34% / 17% on Native), plus the failing Float attempt before Double.
- **any docker-compose**: `normalizeInt` 12% (Native); `Map` building; itable stubs and `String.equals` (JVM).
- **any TC57CIM / cgmes-core**: allocation and GC, `OrderedNodeMap` iteration, `HashMap` building,
  `List.prependedAll`/`map` in `forMap`.
- **struct docker-compose**: `normalizeInt` 15% (Native), `fieldNodes` 11%, regex compile 10%.

## Experiments

## D1 — no regex for removing underscores — ACCEPTED 724967d
Hypothesis: `replaceAll("_", "")` compiles a regex per numeric scalar (39% of struct geo on Native).
Change: `removeUnderscores` in `YamlDecoder.scala` (`indexOf`, then literal `replace`). New
`ScalarDecoderAgreementSuite` compares all built-in scalar decoders and `forAny` with a copy of the old code.
JVM (5 rounds): score +12.19%; any: TC57 -0.2%, core -1.6%, dc +2.5% (overlap), geo +29.7% faster; struct:
dc +3.3% (overlap), geo +47.9% faster. B/op: geo -32% / -44%, dc -5% / -7%, TC57 +1.9%, core +4.3% (see notes).
Native (5 rounds): score +50.60%; any: TC57 -2.0% (overlap), core -0.9% (overlap), dc +16.1%, geo +150.8%;
struct: dc +22.9%, geo +235.6%. B/op -1% to -76%.
Tests: pass.
Notes: the first 3-round run read Native TC57 -2.7% "B slower", so I used the one 5-round re-measure.
The JVM B/op rise on cgmes-core is not real: B/op is bimodal per fork (1616618 or 1703818) on both sides
and in the A/A run; TC57 varies 29.0-30.9M the same way. **Judge JVM B/op on those two against Native's.**

## D2 — no regex for non-finite floats and booleans — ACCEPTED ac721da
Hypothesis: `Tag.nan`/`plusInfinity`/`minusInfinity`/`truePattern`/`falsePattern` matches are ~20% of geo.
Change: string comparisons in `YamlDecoder.scala`; the patterns in `Tag` stay for the resolver.
JVM:    score +33.80%; any: TC57 +14.1%, core +12.1% faster, dc +2.0% (overlap), geo +67.8% faster; struct: dc
+0.7% (overlap), geo +160.4% faster. B/op 0% to -71%.
Native: score +24.57%; any: TC57 +10.4%, core +13.4%, dc +0.3% (overlap), geo +57.8%; struct: dc +1.7%,
geo +85.5%. B/op -1% to -57%.
Tests: pass.

## D3 — forAny numbers without discarded errors — ACCEPTED e7a0ffc
Hypothesis: every width that is too small throws and formats a `ConstructError` (with the source line).
Change: `plainDecimal` fast path (ASCII, no leading zero, at most 18 digits) with the old chain behind it;
`constructFloat` tries Float, Double, BigDecimal without building errors for the first two.
JVM:    score +12.76%; any: TC57 -3.7% (overlap), core -0.3%, dc -0.3%, geo +115.2% faster; struct unchanged.
B/op: geo -52%.
Native: score +11.37%; any: TC57 -1.1% (overlap), core -0.2%, dc +0.1%, geo +84.2% faster; struct geo +4.9%.
B/op: geo -53%.
Tests: pass.

## D4 — forMap as one loop into a builder — REJECTED (patch: rejected/D4.patch)
Hypothesis: `forMap` builds a `Seq`, two tuple sequences and a `Seq[Either]` per mapping.
Change: a `while` loop over `mappings.iterator` into `Map.newBuilder`, stopping at the first `Left`, written
inside the partial function.
JVM (5 rounds):    score +6.22%; any: TC57 +15.0% (overlap), core +10.9%, dc +17.5% faster, geo +0.4%; struct:
dc **-4.3% B slower** (3 rounds: -3.6%), geo -0.2%. B/op -17% to -55%.
Native (5 rounds): score +24.00%; any: TC57 +32.2%, core +56.3%, dc +58.6% faster; struct dc +11.3% (overlap).
B/op -16% to -50%.
Tests: pass (with `CollectionDecoderAgreementSuite`, which also passes on the old code).
Notes: rejected on the JVM struct dc limit only. The gain is large, so retried in another form (D5).

## D5 — the same loop in a private method — REJECTED (patch: rejected/D5.patch)
Hypothesis: D4's JVM struct dc loss comes from how HotSpot inlines the larger partial function body.
JVM (5 rounds):    score +6.63%; any: TC57 +18.3%, core +10.2%, dc +17.9% faster, geo -0.5%; struct: dc -4.9%
(overlap), geo +1.1%. B/op -16% to -55%.
Native (5 rounds): score +21.42%; any: TC57 +21.3%, core +52.0%, dc +55.9% faster; struct: dc +15.6% faster,
geo **-4.6% B slower**. B/op -16% to -50%.
Tests: pass.
Notes: JVM struct dc is ~4% lower in all three runs (D4, D4b, D5), so that is real and the hypothesis is
wrong. Native struct geo hardly uses `forMap` (likely binary layout). Retry after the decoder wrapper changes.

## D6 — built-in decoders without a partial function per call — ACCEPTED 36311d1
Hypothesis: `withSettings` builds a `PartialFunction` per `construct`, and matches twice.
Change: `forScalarNode` / `forSequenceNode` / `forMappingNode` in `YamlDecoder.scala`; public `apply`/`from`
keep their behaviour. No public API change. `CollectionDecoderAgreementSuite` added (passes on old code too).
JVM:    score +11.08%; any: TC57 +6.6%, core +3.5%, dc +5.4% faster, geo +3.1% (overlap); struct: dc +25.4%,
geo +25.0% faster. B/op -14% to +1.2% (any dc: forks of one side alone take 38056 or 38696 B).
Native: score +4.00%; any: TC57 +7.2%, core +4.7%, dc +4.5% faster, geo +0.0%; struct: dc +2.4% (overlap),
geo +5.5% faster. B/op -4% to -10%.
Tests: pass.

## Checkpoint 1 (after D1, D2, D3, D6)
`coreJS/test`, `integration/test`: pass. `perf/gate.sh --profile gate`: PASS.
Against START, 2 rounds: **decode score JVM +86.51%, Native +123.07%**.

| Benchmark | JVM | JVM B/op | Native | Native B/op |
|---|---|---|---|---|
| any cgmes-core | +14.3% | -13% | +19.7% | -17% |
| any TC57CIM | +16.7% | -16% | +17.9% | -18% |
| any docker-compose | +6.7% | -3% | +32.6% | -23% |
| any geo | +371% | -85% | +594% | -92% |
| struct docker-compose | +27.1% | -14% | +37.0% | -24% |
| struct geo | +394% | -86% | +593% | -91% |

Guards: `ParsingBench.fromStringToStruct` JVM dc +8.1%, geo +65.7%; Native dc +8.1%, geo +217%.
Parse-only guards (CorpusBench, ComposeBench, ParsingBench events/node) range from -3.6% (JVM ParsingBench
events geo) to +6.6%. The ones beyond -2% (JVM ParsingBench events geo -3.6%, CorpusBench events TC57 -2.2%,
core -2.1%, node TC57 -2.1%; Native CorpusBench events dynamics -3.1%) run no changed code: only
`YamlDecoder.scala` differs from START. Signs disagree across platforms, and one-round A/A runs moved up to
6% on these. Treated as noise.

## D7 — the forMap loop again, on top of D6 — REJECTED (patch: rejected/D7.patch)
Hypothesis: D4/D5's JVM struct dc loss came from inlining around the partial function, which D6 removed.
JVM (5 rounds):    score +8.95%; any: TC57 +17.8% (overlap), core +15.0%, dc +19.3% faster, geo -0.5%; struct:
dc +4.3% (overlap), geo -0.2%. B/op -16% to -59%.
Native (5 rounds): score +23.33%; any: TC57 +26.3%, core +52.0%, dc +60.1% faster; struct: dc +17.1% faster,
geo **-3.4% B slower**. B/op -17% to -53%.
Tests: pass.
Notes: the JVM loss is gone. Rejected on Native struct geo alone. Its B/op is unchanged to the byte, so it
does not seem to run the changed loop and binary layout is the likely cause, but the limit makes no such
exception. **Worth a maintainer look: +23% Native and +9% JVM are being held back by it.**
An aborted first attempt (an edit script that changed nothing) gave an accidental A/A on the tip after D6:
JVM +0.10%, Native -0.31%, single benchmarks within 2.5%.

## D8 — sequences decoded in one loop into a builder — REJECTED (patch: rejected/D8.patch)
Hypothesis: `constructFromNodes` builds a `Seq[Either]` and `partitionMap`s it.
Change: a `while` loop into `nodes.iterableFactory.newBuilder`, stopping at the first `Left`.
JVM (5 rounds):    score +1.46%; any: TC57 +1.7%, core -2.1% (overlap), dc **-5.8% B slower**, geo +5.9%; struct:
dc +0.6%, geo +9.2% faster. B/op -16% to +2.1%.
Native (5 rounds): score +1.97%; any: TC57 -0.9%, core -3.6% (overlap), dc -0.6%, geo +7.6% faster; struct: dc
+3.1%, geo +6.7% faster. B/op 0% to -23%.
Tests: pass.
Notes: the first 3-round run had cgmes-core B slower on both platforms. Gains on lists are real; the loss on
`any docker-compose` (short lists) is JVM only. A List-only builder might avoid the factory dispatch.

## D9 — forAny and its collection decoders built once — ACCEPTED 17ec3c5
Hypothesis: `implicitly[YamlDecoder[Map[Any, Any]]]` builds new decoders per collection node.
Change: `forAny` returns a lazily built instance holding its `Map` and `Seq` decoders. Signature unchanged.
JVM:    score +2.11%; any: TC57 +6.5% (overlap), core +6.1% faster, others within 0.6%. B/op 0% to -9%.
Native: score +2.11%; any: dc +4.5%, geo +6.5% faster, core -2.0% (overlap); struct within +3.8%. B/op 0% to -3%.
Tests: pass.

## D10 — core tags compared by identity first — ACCEPTED 7d48662
Hypothesis: `String.equals` is 17% of JVM `any docker-compose`: unequal core tags share an 18-character prefix.
Change: `forAny` matches str/map/seq tags by `eq` first; `isNullTag` helper in the built-in decoders. A tag
that is equal but another instance still goes through `equals`.
JVM:    score +10.59%; any: TC57 +10.6%, core +15.6%, dc +20.8% faster, geo +1.3%; struct: dc +6.6%, geo +9.7%
faster. B/op -6% to +0.9%.
Native: score +8.56%; any: TC57 +7.3%, core +16.3%, dc +19.6%, geo +4.1% faster; struct: dc +7.3% faster, geo
-1.8% (overlap). B/op unchanged.
Tests: pass.

## D11 — the forMap loop, after D10 — ACCEPTED e6cf9e4
Hypothesis: D7 again on a changed base (it is the diff of rejected/D7.patch).
JVM (5 rounds):    score +14.86%; any: TC57 +30.7%, core +23.5%, dc +32.0% faster, geo +1.0%; struct: dc +7.4%
faster, geo -0.7%. B/op -16% to -62%.
Native (5 rounds): score +30.92%; any: TC57 +31.9%, core +80.5%, dc +87.3% faster, geo -1.1%; struct: dc +17.1%
faster, geo -2.4% (overlap). B/op -17% to -56%.
Tests: pass.
Notes: **please weigh this one.** The first 3-round run read Native struct geo -5.7% "B slower"; the one 5-round
re-measure reads -2.4% "overlap", which passes. That benchmark has read lower in most forMap-loop runs (D5 -4.6%,
D7 -3.4%) with identical B/op. `perf stat` on the two binaries shows the same instructions per operation and
2% lower IPC, so code layout is the likely cause.
Behaviour: after a failing entry, later entries are no longer passed to the key and value decoders (visible
only to a user decoder with side effects or one that throws).

## D12 — the sequence loop, after D11 — ACCEPTED d6c9429
Hypothesis: D8 again on a changed base (the diff of rejected/D8.patch).
JVM (5 rounds):    score +1.66%; any: TC57 -2.7%, core +0.3%, dc -2.0% (all overlap), geo +2.7%; struct: dc +2.1%,
geo +10.1% faster. B/op -16% to 0%.
Native (5 rounds): score +2.96%; any: TC57 +0.9%, core +0.7%, dc +5.2% faster, geo +5.3%; struct: dc +6.2% faster,
geo -0.3%. B/op -23% to 0%.
Tests: pass.
Notes: the first 3-round run had JVM any dc -1.9% "B slower"; on the one re-measure it is -2.0% "overlap", which
passes. It also lost on D8, so a small JVM cost on short lists is possible. Behaviour: as D11, nodes after a
failing one are no longer passed to the element decoder.

## Checkpoint 2 (after D9, D10, D11, D12)
`coreJS/test`, `integration/test`: pass. Perf gate: PASS.
Against START, 2 rounds: **decode score JVM +148.45%, Native +230.14%**.

| Benchmark | JVM | JVM B/op | Native | Native B/op |
|---|---|---|---|---|
| any cgmes-core | +69.6% | -67% | +160.7% | -64% |
| any TC57CIM | +85.5% | -67% | +68.9% | -62% |
| any docker-compose | +80.2% | -70% | +201.6% | -70% |
| any geo | +395% | -86% | +705% | -94% |
| struct docker-compose | +46.6% | -31% | +76.2% | -42% |
| struct geo | +472% | -88% | +588% | -93% |

Guards: `fromStringToStruct` JVM dc +11.3%, geo +72.0%; Native dc +16.8%, geo +233%. Parse-only guards run
from -2.5% (Native CorpusBench events core) to +5.1%; no parsing code differs from START, and no guard class is
more than 2% slower as a whole.

## D13 — built-in scalar decoders built once — ACCEPTED 6fc3a62 (on allocation)
Hypothesis: every summon of `forDouble` etc. builds a decoder and a `ClassTag` (`ClassTag$.apply` 3.8% of JVM struct geo).
Change: each `def forX` returns a private lazy val. Signatures unchanged.
JVM (5 rounds):    score +0.62%; all overlap (-0.8% to +2.2%); B/op struct geo -6.3%, any TC57 -4.4%, core -3.9%.
Native (5 rounds): score +0.66%; struct geo +11.1% faster, others overlap (TC57 -3.7%, core -1.6%); B/op struct
geo -4.9%, struct dc -1.4%.
Tests: pass.
Notes: below +1% score, so accepted as an allocation win (-3% or more, throughput neutral). The first 3-round
run had Native core -4.9% "B slower" with identical B/op.

## D14 — error messages without stripMargin — ACCEPTED a7e28dc
Hypothesis: struct dc's user decoders try one shape and then another; each miss formats a discarded error
(`StringOps` line iteration 4% on Native).
Change: `Range.errorMsg` and `cannotConstruct` concatenate, with the old template for text containing '|'.
`ErrorMessageAgreementSuite` added (passes on old code).
JVM (5 rounds):    score +3.26%; struct dc +25.1% faster, B/op -29%; others overlap (-1.7% to +1.0%), CorpusBench
-1.7% to +1.2%.
Native (5 rounds): score +1.39%; struct dc +11.4% faster, B/op -8.6%; struct geo -2.7% (overlap), others within
0.5%; CorpusBench -0.6% to -2.2% (all overlap).
Tests: pass.
Notes: the first 3-round run had Native struct geo -3.6% and CorpusBench node cgmes-core -2.3% "B slower",
both with identical B/op; neither is slower by that rule on the 5-round run. Native parse benchmarks all read
slightly low: to be watched at the next checkpoint.

## D15 — forMap reads OrderedNodeMap by index — REJECTED (patch: rejected/D15.patch)
Hypothesis: the iterator's tuple per entry (`OrderedNodeMap$$anon$1.next` 8% of Native any TC57).
JVM:    score -0.57%; struct dc **-4.1% B slower**, B/op +2.7%; any TC57 +4.4% (overlap); others within 3.1%.
Native: score +8.58%; any: TC57 +8.9%, core +19.8%, dc +27.3% faster, B/op -18% to -22%; any geo **-5.2% B slower**;
struct dc +6.4%, geo -2.1%. CorpusBench 0% to +3.8%.
Tests: pass.
Notes: a real Native gain for maps, but it fails on the JVM. A Native-only path would need platform sources.

## D16 — number decoders without Try — ACCEPTED e673582
Hypothesis: `Try(...).toEither` adds wrappers per scalar, which Native does not optimise away.
Change: `parsing(node, type)(expr)` helper (`try`/`NonFatal`) in the eight number decoders.
JVM:    score -0.16%; all overlap except any geo +2.4% faster (-1.8% to +0.4% elsewhere).
Native: score +1.01%; struct geo +4.9% faster, B/op -5.1%; others overlap (-1.1% to +1.3%).
Tests: pass.
Notes: a small win, just over the +1% bar.

## D17 — derived decoders compare tags by identity too — REJECTED (patch: rejected/D17.patch)
Hypothesis: `CoreSchemaTag.equals` is still 2.4% of JVM struct dc (null checks in `YamlDerivationUtils`).
Change: D10's `isNullTag` moved to `Tag.isNull` and used in the derivation runtime.
JVM:    score -0.82%; all overlap (-1.4% to +0.2%).
Native: score -1.84%; any TC57 -3.1%, dc -2.7%, struct geo -1.6% "B slower".
Tests: pass.
Notes: slower even where no derived decoder runs; moving the helper out of `YamlDecoder` probably costs a
module access on Native (not verified).

## D18 — fieldNodes reads parsed mappings by index — REJECTED (patch: rejected/D18.patch)
Hypothesis: `fieldNodes` is 20% of Native struct dc, half of it the iterator's tuple per entry.
JVM:    score -1.30%; any TC57 -5.1% and struct dc -2.8% "B slower", others overlap; struct dc B/op +1.1%.
Native: score +1.26%; struct dc +9.3% faster (B/op -12%), struct geo -1.6% "B slower", others overlap.
Tests: pass.
Notes: like D15, a real Native gain that the JVM does not share: HotSpot already removes the tuple there.

## D19 — cached ClassTags for the collection decoders — OPEN (patch: open/D19.patch)
Hypothesis: `forList` etc. materialise a `ClassTag` on every summon (`ClassTag$.apply` ~4% of JVM struct geo).
STOP arrived while it was being measured. JVM (3 rounds): score +0.29%, all overlap, B/op unchanged. Native: not
measured. Nothing so far suggests it is worth finishing.

## Final checkpoint (STOP)
All test suites, `coreJS/test`, `integration/test`: pass. Perf gate: PASS.
Against START, 3 rounds: **decode score JVM +161.35%, Native +239.80%**. Per benchmark and guards:
`REPORT-decode.md`.
