# TODO

Remaining work on the fork. Background on the parser is in [PARSER.md](PARSER.md).

## Hearth derivation (merged into `main` on 2026-12-21)

- [x] Reviewed, enums written as names by default, merged (`c1703db5`). Parsing perf vs the pre-merge `main`: events
  unchanged, `fromStringToNode` 3-4% slower and up to +1.4% B/op on two files, within the gate's thresholds.
- [ ] Bump Hearth to 0.4.7 when released: one line, `hearthVersion` in `project/Deps.scala`, and drop the
  Sonatype snapshots resolver from `build.sbt`. First check that 0.4.7 has the snapshot-only APIs listed in the
  report (`Enum.Cases`, `Method#visibilityString`, `Annotations.parse`, `Type#isProperType`,
  `SummoningResult#candidateMacroFailure`, `Data#asFiniteDuration`, `Expr.summonImplicitWith`).
- [ ] Ask Hearth whether `Expr.summonImplicitIgnoring` can work on Scala 3.3. The port works around it in
  `internal/derivation/commons/UserInstances.scala` (`summonExprIgnoringCompat`).
- [ ] API cleanups before the first release (not decided): overlapping entry points (`derived`/`derive`,
  `encode`/`decode`, `toYamlString`/`fromYamlString`, `syntax`), public `policy`/`debug`/`AllowDerivation`,
  `YamlConfig` as a case class with a hidden `private var`.
- Report: `~/.swarm/fetched/scala-yaml-hearth/outbox/REPORT.md`. Box `scala-yaml-hearth` is suspended.

## Parser correctness, Node model, comments, iso tests

Plan, reasoning and the grouped list of all 155 failing suite cases: [PARSER.md](PARSER.md#roadmap). Suite state
(yaml-test-suite data-2022-01-17, 402 cases): 247 pass, 65 events-differ, 54 wrongly-rejected, 36 wrongly-accepted,
0 crash. Ratchet: `loop/ratchet.txt`; perf gate: `perf/gate.sh --profile gate`.

- [x] Suite tooling: `loop/groups.tsv` and `-Dyaml-suite.group`.
- Loop worker: GitHub issues #1-#18 (labels `loop:*`), branch `loop`; `compose/` allowed in #1, #9, #11, #12, #14, #16.
- [ ] 1. Group A: empty values tagged `!!null` (12 cases).
- [ ] 2. Characters and reader: lone CR, NUL truncation, `\u3000` as a separator, tabs as indentation (base for F1).
- [ ] 3. Scanner rewrite: groups E2 (block scalars), E1 (folding), G, F2; trailing garbage like `[a] ]`, 1024+ char
  implicit keys. Key table designed so the `?` token fits in later.
- [ ] 4. Parser: require `StreamEnd`; accept `%YAML`, ignore unknown directives (group C).
- [ ] 5. Composer: iterative instead of recursive (StackOverflowError at ~20k nesting levels).
- [ ] 6. Node model, in one release: ordered mappings (`VectorMap`, measured with the perf gate), `presentation`
  field (scalar style, flow/block, indentation, anchors/aliases, explicit tags, document markers, comments),
  position- and presentation-free equality, duplicate-key policy.
- [ ] 7. Semantic iso tests: `parse(print(parse(x))) == parse(x)` over passing suite cases and the LinkML corpus.
  Catches the printer emitting `?` keys the parser can't read back.
- [ ] 8. Comments behind a new parser setting (off by default, zero cost when off): block, inline, end comments and
  blank lines, attached to nodes, written by the printer. Then faithful iso tests (`print(parse(x)) == x` on a
  curated Compose/Kubernetes/CI corpus).
- [ ] 8b. Later: `@comment` annotation so derived encoders write comments.
- [ ] 9. Merge keys `<<` (on by default) and the alias and depth limits (50 / 50) in `ParseSettings`.
- [ ] 10. Uncommon features: groups B (tags) and D (explicit, empty and collection keys), then the rest of F3.
- [ ] Remaining issues noted in Plokhotnyuk's code: partial escapes, escaped break plus empty line, quoted
  trailing whitespace, the AbstractMapView hack in Composer.

## Decisions

Taken 2026-12-21, recorded in [PARSER.md](PARSER.md#decisions): `ParseSettings` (final class); duplicate keys error by
default; multi-document `parseYaml` errors by default (keep first / keep last as options); merge keys on by default;
depth and alias limits 50 / 50; aliases stay shared nodes, printed back by identity; enums as strings by default;
Node equality content-only, plus a separate exact comparison. Loop worker scope: roadmap steps 1-8 and F3, not
merge keys and not the uncommon groups B and D.

## Derivation bugs (on `main`, kept as-is by the Hearth port)

- [x] Enums lose their value: `Color.Red` encodes as `{}`, and `{}` decodes to the first case, so `Green`
  round-trips to `Red`. `"Red"` does not decode at all ("Cannot parse ScalarNode(Red, ...)").
  Fixed: enums are written as their names by default (`withoutEnumAsStrings` restores the old encoding).
- [ ] Untagged sums: a case object subtype accepts any mapping, so `z: 1` decodes to the case object with no error.
  The case object's name as a scalar (`S3`) does not decode either.
- [ ] Field order lost past 4 fields: a 6-field case class prints `f4, f3, f6, f5, f2, f1`. The parser keeps order
  (the composer builds a `ListMap`); nodes built in code lose it: `MappingNode.apply(pairs*)` and derived encoders
  call `.toMap`. Fixed by Node-model step 6.

## Smaller fixes

- [ ] Scala.js Double/Float printing (`3.0` prints as `3`; no separate Float), then remove the two `assume`
  gates in `YamlEncoderSpec` ("mapping of sequences") and `DecoderSuite` ("decode into Map[Any, Any]").

## Release and upstream

- [ ] Push `PARSER.md` and `TODO.md` (local `main`, not pushed).
- [ ] Release notes: output changes from the perf-fork merge (`- key: value` compact sequences, `[]`/`{}` for
  empty collections, real newlines), and binary breaks against 0.3.3 (`YamlEncoder.isCharNonPrintable`,
  `escapeSpecialCharacters`, `EventKind` shapes; Scala 3 `DecoderMacros`/`EncoderMacros` removed by the Hearth port).
- [ ] Upstream to VirtusLab where it makes sense, e.g. the `%%` → `%%%` test-dependency fix (JS/Native tests ran
  zero tests before), the K8sConfigSpec skip.
