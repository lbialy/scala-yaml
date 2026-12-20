# Parser: how it works and what is wrong with it

State as of 2026-12-20, `main` at the perf-fork merge. yaml-test-suite data-2022-01-17: **247 of 402 cases pass**, 65 produce the wrong events, 54 reject valid input, 36 accept invalid input, none crash.

This document records reservations about the loading side of the library: reader, tokenizer, parser, composer. Every bug listed under [Confirmed bugs](#confirmed-bugs) was reproduced on `main` with `parseYaml`; the input, the result and the result the YAML 1.2.2 spec requires are given. Items marked *(from the code)* were found by reading and not reproduced.

## Pipeline

```
String ─▶ StringReader ─▶ StringTokenizer ─▶ ParserImpl ─▶ ComposerImpl ─▶ Node
          (chars, pos)    (tokens)            (events)      (graph)
```

All under `core/shared/src/main/scala/org/virtuslab/yaml/internal/load/`.

| Stage | File | Lines | Role |
|---|---|---:|---|
| Reader | `reader/Reader.scala` | 151 | Cursor over the input `String`: `peek(n)`, `skipCharacter`, line/column tracking. Returns `'\u0000'` past the end. |
| Tokenizer | `reader/Tokenizer.scala`, `reader/TokenizerContext.scala` | 787 + 87 | Scanner. Tracks an indentation stack, flow nesting depth and a queue of "potential keys" (tokens that may turn out to be an implicit key once a `:` is seen). Emits `MappingStart`/`SequenceStart`/`BlockEnd` for block structure. Decodes scalar content (quoting, escapes, folding, chomping) in place. |
| Parser | `parse/ParserImpl.scala` | 454 | Table-free LL parser driven by an explicit stack of `Production`s. The grammar is in the comment at the top of the file. Resolves tag handles against `%TAG` directives. |
| Composer | `compose/Composer.scala` | 174 | Recursive descent over the event `List`, builds `Node`s, resolves aliases through a `HashMap[Anchor, Node]`. |

`parseYaml` runs the parser to completion (`getEvents()` returns a `List[Event]`), then composes. Nothing streams.

The printer (`internal/dump/`) is outside the scope of this document except where its output cannot be read back.

## Architectural reservations

These are the reasons individual fixes keep turning into special cases. Each is the root of several bugs below.

### 1. The character classes are not YAML's

YAML whitespace is space and tab (`s-white`); line breaks are LF, CR and CRLF (`b-break`). The tokenizer uses `Character.isWhitespace` throughout: `skipUntilNextToken`, `isDocumentStart`, `isDocumentEnd`, the anchor scanner, the reader's `skipWhitespaces`, `isNextWhitespace` for `:` and `-`. That function is also true for `\u000B`, `\u000C`, `\u001C`–`\u001F` and the Unicode space separators (`\u2000`–`\u200A`, `\u3000`, …).

The result: an ideographic space ends a key (bug 11), tabs are accepted as indentation (bug 4), and the rules for when `:`, `-` and `#` are indicators differ from the spec in ways that are hard to see in the code.

There is no single table of character classes (`c-indicator`, `c-flow-indicator`, `ns-char`, `ns-plain-safe`…). Each scanner function checks its own ad hoc set of characters.

### 2. Line breaks are checked in a dozen places and lone CR is not one

`c == '\n' || c == '\r' && in.peek(1) == '\n'` is repeated across the tokenizer, and `isNewline` in the reader means the same thing. A lone `\r` is a line break in YAML 1.2 but is content here (bug 23). Worse, `StringReader.skipCharacter`, `read` and `skipWhitespaces` consume the character *after* a lone `\r` as if it were the `\n` of a CRLF pair *(from the code)*, so positions and content go wrong after one.

### 3. `'\u0000'` doubles as end of input

`peek` returns `'\u0000'` past the end, and every scanner loop treats `'\u0000'` as EOF. A NUL in the input silently ends the document (bug 17). The spec excludes NUL from `c-printable`, so it should be an error. EOF should be a sentinel that cannot occur in a `String`, such as `-1` from an `Int`-returning `peek`.

### 4. Whitespace and folding are implemented five times

There are six skip helpers with different semantics: `skipUntilNextToken` (whitespace including newlines, plus comments), `skipSpaces` (spaces only), `skipUntilNextIndent` (spaces up to a column), `skipUntilNextChar` / `skipWhitespaces` (all `isWhitespace`, including newlines), `skipComment`, and `parseBlockHeader`.

Line folding (newline → space, empty line → `\n`, trim surrounding whitespace) is written separately for plain scalars (`readLines`), single-quoted, double-quoted (twice: normal breaks and escaped breaks) and folded block scalars (`readFolded`). Each version handles a different subset of the rules: trailing whitespace before a break is trimmed in neither the plain nor the quoted versions (bugs 10, Q3), empty lines after an escaped break are dropped in one (Q2), more-indented lines are handled only in the block one.

Folded block scalars also run chomping twice: once inline at the end of `readFolded`, which deletes trailing spaces and newlines, and again in `BlockChompingIndicator.removeBlankLinesAtEnd`. The inline pass deletes content spaces (bug 9) and calls `sb.charAt(sb.length - 1)` in a loop that can empty the builder *(from the code)*.

### 5. Implicit keys use a token queue, not the spec's rules

Tokens that might start an implicit key (scalar, anchor, tag, alias) are parked in `ctx.potentialKeys`. When a `:` arrives, a `MappingKey` token is inserted in front of them. When the line changes or a block ends, they are flushed as ordinary tokens.

This is close to what libyaml does, but without its bookkeeping. There is one queue rather than one possible key per flow level. There is no 1024-character limit (bug 27). "Must be on one line" is checked only for the first parked token. `isPlainKeyAllowed` is a single flag that every newline sets to `true`, flow context included.

There is no token for the explicit key indicator `?` at all.

### 6. Keys can only be scalars

`ParseMappingEntry ::= mapping_key ParseScalar ParseMappingValue`, and the flow mapping entry is the same. Block and flow mapping keys are therefore limited to a scalar or an alias. Explicit keys (`? key`), collection keys (`[a, b]: c`, `{[a]: b}`) and empty keys are all unparseable (bugs 1, 18, 25). The test suite has 22 failing `explicit-key`, 12 `empty-key` and 8 `complex-key` cases.

The `Node` model and the printer *do* support collection keys, and the printer writes them with `?`. **The library emits YAML it cannot read** (bug 2).

### 7. The parser does not check that the stream ended

`ParseDocumentStartOpt` falls through on any token it does not recognize, and `ParseStreamEnd` emits `StreamEnd` without checking that the current token is `StreamEnd`. Anything left after the last complete node is ignored (bug 13). This probably accounts for some of the 36 wrongly-accepted cases; that has not been checked case by case.

### 8. Errors escape the `Either`

Scanner errors are exceptions converted to `Left` at `getEvents()`, which is fine. But only `YamlError` is caught. The composer recurses once per nesting level (`composeNode` → `composeSequenceNode` → `composeNode`), and so do parts of the parser (`getNextEventImpl` calls itself). Deep nesting throws `StackOverflowError` straight out of `parseYaml` (bug 16). For a library that parses untrusted config, that is a denial-of-service vector. Any `IndexOutOfBoundsException` from the scanner's `charAt` calls would escape the same way.

### 9. Batch-only, whole-input design

`parseYaml` materializes every event as a `List[Event]` before composing. `StringReader` splits the whole input into a `Vector` of lines up front, only for error messages, and every `Range` holds a reference to it. There is no way to parse from a `Reader`/`InputStream` or to stop after the first document. That is acceptable for config files but rules out large inputs.

### 10. Node equality includes positions

`ScalarNode`, `SequenceNode` and `MappingNode` are case classes whose `pos` takes part in `equals`/`hashCode`. Two `a` keys at different positions are different `Map` keys, so duplicate keys are kept silently (bug 24). A key constructed by the user, with `pos = None`, never matches a parsed key with `Map.get`. That is why lookups in decoders scan the mapping, and why Plokhotnyuk's July PR made `getEvents` public to work around O(n²) access.

### 11. Directives

`%YAML` throws "YAML directives are not supported yet", so any document starting with `%YAML 1.2` is rejected (bug 3). The spec says unknown directives should be ignored with a warning; here they are fatal (bug 28). `%` is treated as a directive anywhere a token can start, not only at the beginning of a line before a document.

### 12. Smaller design points

- **The empty node overrides explicit tags.** The production for an empty node replaces the node's tag with `!!null` (`metadata.withTag(Tag.nullTag)`), even when the input gave one: `a: !!str` should be an empty string with tag `!!str` *(from the code)*.
- **`parseYaml` ignores extra documents.** Given a multi-document stream, it returns the first document and drops the rest without an error (bug 14). This may be intended, but it should be documented or rejected.
- **Columns are UTF-16 code units.** A surrogate pair counts as two columns, so error positions drift after emoji *(from the code)*. Lines in error messages are 0-based ("line 0").
- **Escape decoding is partial.** Double-quoted strings decode `\n \r \t \b \f \" \\ \uXXXX` and escaped line breaks. `\0 \a \v \e \N \_ \L \P \xXX \UXXXXXXXX` and `\<TAB>` are not decoded, and unknown escapes are accepted as the bare letter (bugs Q1).
- **Reserved indicators are accepted.** `@` and `` ` `` cannot start a plain scalar but are accepted (bug 12).

## Confirmed bugs

Reproduced on `main` after the perf-fork merge. "Should be" is the YAML 1.2.2 reading; for errors, any error is fine.

### Input and whitespace

| # | Input | Result | Should be |
|---|---|---|---|
| 4 | `a:\n\tb: 1` | `{a: {b: 1}}` | error: tabs are not allowed in indentation |
| 11 | `a:\u3000b` | `{a: b}` | scalar `"a:\u3000b"` (`\u3000` is not YAML whitespace) |
| 17 | `a: b\u0000c: d` | `{a: b}` | error: NUL is not printable |
| 21 | `a: b\t# c` | `{a: "b\t# c"}` | `{a: b}` (a tab separates a comment like a space) |
| 23 | `a: 1\rb: 2\r` | error | `{a: 1, b: 2}` (lone CR is a line break) |

### Plain scalars

| # | Input | Result | Should be |
|---|---|---|---|
| 10 | `a: x  \n  y` | `{a: "x   y"}` | `{a: "x y"}` |
| 12 | `a: @foo` | `{a: "@foo"}` | error: `@` is reserved |
| 27 | 1100-char key followed by `: v` | accepted | error: implicit keys are limited to 1024 characters |

### Quoted scalars

| # | Input | Result | Should be |
|---|---|---|---|
| Q1 | `a: "\x41"`, `"\e"`, `"\0"`, `"\U0001F600"` | `x41`, `e`, `0`, `U0001F600` | `A`, ESC, NUL, 😀 |
| Q1 | `a: "\q"` | `q` | error: invalid escape |
| Q2 | `a: "x\⏎⏎  y"` | `xy` | `x\ny` |
| Q3 | `a: "x   ⏎  y"` | `x    y` | `x y` |
| 19 | `a: 'b'#c` | `{a: b}` | error: a comment needs whitespace before `#` |

### Block scalars

| # | Input | Result | Should be |
|---|---|---|---|
| 7 | `a: \|⏎⏎  x⏎` | `"x\n"` | `"\nx\n"` (leading empty lines are content) |
| 9 | `a: >⏎  x  ⏎` | `"x\n"` | `"x  \n"` (trailing spaces on a content line are content) |
| 22 | `a: >⏎  ⏎⏎b: 1⏎` | `{a: "b: 1\n"}` | `{a: "", b: 1}`: **the next key is swallowed into the scalar** |

### Keys and mappings

| # | Input | Result | Should be |
|---|---|---|---|
| 1 | `? a⏎: b` | error | `{a: b}` |
| 2 | `MappingNode(SequenceNode(a) -> b).asYaml`, then parse | printer writes `?⏎  - a⏎: b`; parsing it fails | round trip |
| 18 | `[a, b]: c` | error | `{[a, b]: c}` |
| 25 | `{[a]: b}` | error | `{[a]: b}` |
| 24 | `a: 1⏎a: 2` | both entries kept | error, or a documented policy (keys must be unique) |

### Directives, documents, stream

| # | Input | Result | Should be |
|---|---|---|---|
| 3 | `%YAML 1.2⏎---⏎a: 1` | error | `{a: 1}` |
| 28 | `%FOO bar⏎---⏎a` | error | `a` (unknown directives are ignored) |
| 13 | `[a] ]` | `[a]` | error: trailing content |
| 14 | `a⏎---⏎b` with `parseYaml` | `a` | error, or a documented "first document" policy |

### Robustness

| # | Input | Result | Should be |
|---|---|---|---|
| 16 | 20 000 nested `[` | `StackOverflowError` thrown from `parseYaml` | a `Left`, or a depth limit |

## Test-suite failures by area

Counts of non-passing cases per yaml-test-suite tag; a case has several tags. Full per-case results are in `integration-tests/target/yaml-suite-results.json` after `sbt 'integration/testOnly *OfficialTestSuiteSpec'`.

| Tag | Failing | | Tag | Failing |
|---|---:|---|---|---:|
| whitespace | 48 | | tag | 17 |
| mapping | 40 | | folded | 17 |
| scalar | 35 | | 1.3-err | 16 |
| flow | 31 | | 1.3-mod | 13 |
| sequence | 28 | | empty-key | 12 |
| error | 24 | | indent | 12 |
| explicit-key | 22 | | directive | 11 |
| double | 18 | | header | 10 |
| comment | 18 | | complex-key | 8 |
| literal | 17 | | anchor | 8 |

- **Wrongly accepted (36):** 2G84/00 2G84/01 4EJS 4H7K 4JVG 55WF 5LLU 8XDJ 9C9N 9HCY 9JBA BS4K CML9 CQ3W CVW2 DK4H DK95/01 G5U8 H7J7 HRE5 KS4U QB6E S98Z SU5Z U99R VJP3/00 W9L4 X4QW Y79Y/000 Y79Y/003 Y79Y/004 Y79Y/005 Y79Y/006 Y79Y/008 YJV2 ZXT5
- **Wrongly rejected (54):** 27NA 2JQS 2LFX 35KP 4FJ6 57H4 5WE3 6BFJ 6LVF 6M2F 6PBE 6ZKB 7W2P 9DXL 9MMW A2M4 BEC7 C4HZ DK95/07 EHF6 FH7J FRK4 GH63 JTV5 KK5P L94M LX3P M5C3 M5DY MUS6/02–06 NHX8 NKF9 PW8X Q9WF RR7F RTP8 RZP5 S3PD S9E8 SBG9 SKE5 UKK6/00 UKK6/02 V9D5 W4TN WZ62 X38W X8DW XW4D ZWK4
- **Wrong events (65):** see the results file.

## Recommendation: rewrite the scanner, patch the rest

The parser and composer are small and mostly sound. Their problems are specific: no explicit or collection keys, no end-of-stream check, recursion, the empty-node tag. Those are each a focused change.

The scanner is where the design is wrong. Items 1–5 are not bugs that can be fixed one at a time: they are missing infrastructure. An agent loop working case by case would add more special cases to the six skip helpers and five folding routines, and each fix would risk the cases that pass by accident today.

Proposed order:

1. **Characters and reader.** Introduce YAML character classes (one place, spec production names), a reader with a real EOF sentinel, and CR/CRLF/LF handled in one function. Fixes bugs 4, 11, 17, 21, 23 and the lone-CR consumption bug.
2. **Scanner rewrite**, following the spec's productions and libyaml's simple-key table: one possible simple key per flow level with the 1024 limit, a `?` token, one line-folding routine shared by all scalar styles, block scalar indentation auto-detection that looks at leading empty lines, and chomping done once. Keep Plokhotnyuk's fast paths (bulk skipping of plain-scalar runs, no intermediate collections), since the perf gate now measures against them.
3. **Parser:** explicit key and empty key productions; node productions for keys instead of `ParseScalar`; require `StreamEnd` after the last document; keep explicit tags on empty nodes; accept `%YAML`, ignore unknown directives.
4. **Composer:** iterative instead of recursive, or a configurable depth limit; a duplicate-key policy; catch non-`YamlError` throwables at the API boundary.
5. **Out of scope for the parser but blocking round trips:** position-free `Node` equality (item 10) and the iso tests from the backlog, which will catch printer/parser disagreements like bug 2 automatically.

Throughout: the ratchet (`loop/ratchet.txt`) must not lose a case, and `perf/gate.sh` must pass at every step.
