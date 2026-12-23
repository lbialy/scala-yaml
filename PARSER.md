# Parser: how it works, what is wrong with it, and the plan to fix it

The reference document for correctness work on the loading side (reader, tokenizer, parser, composer), the `Node` model, comments and round-trip (iso) tests. Task tracking is in [TODO.md](TODO.md); this document holds the reasoning and the plan.

**Now (batch 2, 2026-12-22): all 402 of 402 cases of yaml-test-suite data-2022-01-17 pass.** The rest of this section and the bug tables describe the starting point.

State as of 2026-12-20, `main` at the perf-fork merge. yaml-test-suite data-2022-01-17: **247 of 402 cases pass**, 65 produce the wrong events, 54 reject valid input, 36 accept invalid input, none crash.

Every bug listed under [Confirmed bugs](#confirmed-bugs) was reproduced on `main` with `parseYaml`; the input, the result and the result the YAML 1.2.2 spec requires are given. Items marked *(from the code)* were found by reading and not reproduced.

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

`parseYaml` composes each event as the parser produces it (`compose/EventSource.scala`), then parses what is left of the input for its errors. `parseManyYamls`, and `parseYaml` with `MultipleDocuments.KeepLast`, run the parser to completion first (`getEvents()` returns a `List[Event]`).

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

`parseYaml` composes while it parses and keeps no list of events; `parseManyYamls` still builds a `List[Event]` first. Every `Range` holds a reference to the input, which is split into a `Vector` of lines on first use, for error messages only. There is no way to parse from a `Reader`/`InputStream` or to stop after the first document. That is acceptable for config files but rules out large inputs.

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

## Test-suite failures, grouped by root cause

All 155 failing cases, each in exactly one group, **in priority order**: groups for features common in real configuration files first, groups for uncommon features (B, D) last. Full per-case results are in `integration-tests/target/yaml-suite-results.json` after `sbt 'integration/testOnly *OfficialTestSuiteSpec'`.

The grouping was made from the one-line diagnostic of each case, not by debugging each one: expect a few cases to move when someone looks closely. Priority is not execution order: E1, E2 and F1 need the reader and scanner work of the [roadmap](#roadmap) first.

| Priority | Group | Cases | Status | Where the fix lives |
|---:|---|---:|---|---|
| 1 | **A** Empty values tagged `!!null` in the event stream | 12 | wrong events | parser (item 12, first bullet) and the composer's null handling, which relies on that tag today |
| 2 | **E2** Block scalars: leading empty lines, chomping, indentation indicators, tabs | 20 | wrong events | scanner, block scalar scanning |
| 3 | **E1** Line folding in quoted and plain scalars, tabs, escaped `\r\n` | 19 | wrong events | scanner, one shared folding routine (item 4) |
| 4 | **C** `%YAML`, unknown directives, document markers around them | 13 | wrongly rejected | scanner (directives) and parser (item 11) |
| 5 | **G** Plain scalars starting with an indicator (`::vector`, a lone `-` or `:`), indentation with anchors | 6 | mixed | scanner, plain scalars |
| 6 | **F2** Flow-collection syntax errors | 11 | wrongly accepted | scanner/parser flow handling, end-of-stream check (item 7) |
| 7 | **F1** Tabs as indentation, invalid whitespace | 14 | 13 wrongly accepted, 1 rejected | reader and character classes (item 1), block scalars |
| 8 | **F3** Other invalid input: escapes, `#` without a space before it, invalid anchors or tags, `\|0` headers | 12 | wrongly accepted | spread out |
| 9 | **B** *(uncommon)* Tags: `!` non-specific tag, verbatim `!<…>`, `%TAG`, local tags, tags on empty values in flow | 11 | mixed | parser, tag resolution |
| 10 | **D** *(uncommon)* Explicit `?` keys, empty keys, collections as keys | 37 | mostly wrongly rejected | scanner `?` token and key table (item 5), parser key productions (item 6) |

Cases per group:

- **A:** 4ABK 6KGN 6XDY 8KB6 9BXH C2DT CFD4 LE5A PUW8 UKK6/01 UT92 W42U
- **E2:** 4Q9F 4QFQ 6VJK 7T8X 93WF 96NN/00 96NN/01 DWX9 F6MC JEF9/00 JEF9/01 JEF9/02 K527 K858 L24T/01 MJS9 R4YG T26H TS54 Y79Y/001
- **E1:** 6WPF 7A4E 9TFX 9YRD DC7X DE56/01 DE56/03 DE56/04 DE56/05 EX5H G4RS HS5T NAT4 NB6Z NP9H PRH3 Q8AD T4YY TL85
- **C:** 27NA 2LFX 6LVF 6ZKB 9DXL BEC7 MUS6/02 MUS6/03 MUS6/04 MUS6/05 MUS6/06 RTP8 W4TN
- **G:** DBG4 HM87/00 RZP5 SKE5 SM9W/00 SM9W/01
- **F2:** 4H7K 9C9N 9JBA CML9 CVW2 DK4H G5U8 KS4U VJP3/00 YJV2 ZXT5
- **F1:** 4EJS 5LLU DK95/01 DK95/07 S98Z SU5Z W9L4 X4QW Y79Y/000 Y79Y/003 Y79Y/004 Y79Y/005 Y79Y/006 Y79Y/008
- **F3:** 2G84/00 2G84/01 4JVG 55WF 8XDJ 9HCY BS4K CQ3W H7J7 HRE5 QB6E U99R
- **B:** 52DL 57H4 7FWL 8MK2 C4HZ EHF6 FH7J M5C3 S4JQ UGM3 WZ62
- **D:** 2JQS 2XXW 35KP 4FJ6 5WE3 6BFJ 6M2F 6PBE 7W2P 9MMW A2M4 CT4Q DFF7 FRK4 GH63 JTV5 KK5P L94M LX3P M2N8/00 M2N8/01 M5DY NHX8 NKF9 PW8X Q9WF RR7F S3PD S9E8 SBG9 UKK6/00 UKK6/02 V9D5 X38W X8DW XW4D ZWK4

## Which YAML features matter

The test suite says nothing about how often a feature is used. This is the judgement behind the group order, aimed at YAML as a configuration language (Docker Compose, Kubernetes, CI pipelines, OpenAPI):

- **Common, do early:** block scalars `|` and `>` with chomping (ConfigMaps, CI scripts), multi-line quoted and plain scalars, multi-document streams (Kubernetes manifests), `%YAML 1.2` at the top of a file, comments (see [Comments](#comments)).
- **Anchors and aliases are common, not fringe.** Compose files, GitLab CI, CircleCI and OpenAPI documents use them, usually with the **merge key** `<<: *defaults`. Anchors already mostly work (17 of 25 suite cases pass). Merge keys were not supported before batch 2: they are a YAML 1.1 type, not part of the 1.2 core schema, so the suite does not test them. Add them, on by default (see [Decisions](#decisions)), together with a **limit on alias expansion** (done, see `ParseSettings`).
- **Uncommon, do last (batch 2):** explicit `?` keys, collections as keys, empty keys (they cannot map to a Scala `Map[String, …]` anyway); `%TAG` directives, local and verbatim tags, the non-specific `!` tag; most wrongly-accepted inputs (the parser is too lenient, which rarely hurts users).

## Node model: order, presentation, equality

Round trips (`yaml → Node → yaml`) and comments need the `Node` model to keep more than it does today. The parsed tree already loses comments, scalar styles, flow/block style, indentation and anchor names.

### Key order

The parser already keeps key order: the composer builds an immutable `ListMap` (`compose/Composer.scala`, `composeMappingNode`). Order is lost when nodes are **built in code**: `MappingNode.apply(pairs*)` and the `YamlPrimitive` pair overload call `.toMap`, and so do derived encoders, both the old Mirror-based ones and the Hearth port (`YamlDerivationUtils.scala`, first lines). That is why a case class with more than four fields prints its keys in hash order.

`ListMap` is the wrong structure to standardize on. In the 2.13 standard library (which Scala 3 uses too), `immutable.ListMap` lookup, insertion and removal are O(n). Building one is cheap (the perf gate passes with the composer building them), but derived decoders look up each field, so decoding a mapping of n keys into k fields is O(n·k).

Plan:

- Use **`VectorMap`**: insertion-ordered with effectively constant-time lookup, at some extra memory and build cost. Keep the declared field type `mappings: Map[Node, Node]`, so the public API does not change; guarantee insertion order in every constructor (`MappingNode.apply` overloads, derivation runtime, composer).
- Measure with the perf gate (`fromStringToNode`, B/op). If `VectorMap` costs too much, store the entries as an array of pairs and build a lookup index lazily on the first `get`.
- Do it together with position-free equality (item 10): once equality ignores positions, duplicate keys collide on insertion, so the duplicate-key policy (bug 24) has to be decided in the same change.

### Presentation

Store how a node was written, so the printer can write it back the same way:

- **Scalar style:** plain, single-quoted, double-quoted, literal, folded; for block scalars also the chomping indicator and an explicit indentation indicator. The events already carry the style (the suite compares it); the composer drops it.
- **Collection style:** flow or block. The events already carry it (`SequenceStart(flow = true)` since the perf-fork merge).
- **Indentation:** per block collection, the indentation of its entries relative to the parent. For a block sequence that is a mapping value, whether it is indented (`key:⏎  - a`) or not (`key:⏎- a`): the most visible style difference in real files, and Kubernetes manifests use both. It has to be per node, not per document, because YAML lets every collection choose its own indentation. Also the content indentation of block scalars.
- **Also needed for faithful round trips:** anchor names and aliases (today the composer resolves an alias to the anchored node, so printing duplicates the content and loses `&a` / `*a`), explicitly written tags versus resolved ones (`!!str 1` versus `"1"`), document markers `---` / `...` and directives.

Design rules:

1. **One optional field, not many.** Put everything above, comments included, into a single `presentation` value on each node, with a shared empty instance as the default. Nodes built in code have none, and the printer chooses as it does today. Later additions then do not change `Node`'s signatures again.
2. **Excluded from `equals` and `hashCode`,** like positions (item 10). Equality is semantic.
3. **Avoid an allocation per node.** Scalar styles form a small finite set (style × chomping × indentation indicator), so they can be interned; only comments and unusual indentation need their own objects. The perf gate decides.
4. **Binary compatibility:** adding fields to the `Node` case classes changes their constructors, `copy` and `apply`. Compatibility with 0.3.3 is already broken by the perf-fork merge (`YamlEncoder.isCharNonPrintable`, `escapeSpecialCharacters`), so make **all** `Node` shape changes (ordered maps, presentation, equality) in the same release.

## Comments

**Status:** parsing with comments (`ParseSettings.withComments(true)`, off by default), printing them back and the faithful iso tests (`FaithfulIsoSuite`) are implemented.

**Goal:** YAML as a configuration format, where comments carry reasons and context for the next reader (person or agent), as in Docker Compose files. Parsing to a `Node` and printing it back keeps comments. Decoding into classes drops them (there is nowhere to put them). Later, an `@comment` annotation on derived types will let encoders write comments.

### How it works

- **Off by default.** With the setting off the scanner skips comments exactly as before: the only cost is a test of one boolean where a comment or a line break is skipped (the perf gate verifies that it is not measurable).
- **Scanner.** With the setting on, `skipUntilNextToken`, a block scalar header, a directive line, and the end of a plain or block scalar record every comment and every blank line in a side queue (`CommentRecord`: offset, line, column, text, whether it is inline). The token stream is unchanged, so the simple-key table and the grammar do not see comments. A comment is *inline* when something precedes it on its line **and** the last scalar, alias or flow collection ended on that line; anything else (`- # c`, `--- # c`, an own-line comment) is not.
- **Parser.** Before it hands out an event it takes the queued comments located before that event and hands them out first, as `EventKind.Comment(text, inline, column)` and `EventKind.BlankLine`. Comment events are the only new events, and exist only with the setting on.
- **Composer.** Keeps the own-line comments and blank lines of the events seen so far as *pending*, gives them to the next node, takes an inline comment that directly follows a node, and gives the rest to the collection or document that closes. The result is in `node.presentation.comments`: `Comments(block, inline, end)`, a list of `Comment(kind, text, column)` where `kind` is `Block`, `Inline`, `End` or `BlankLine` (the four kinds of the snakeyaml-engine model). `text` is what follows the `#`, exactly; `column` is the column of the `#`. Equality ignores comments; `sameAs` compares them.

### Attachment rules

Each rule has a test in `CommentSuite` (the test name starts with the rule number). In the examples `⏎` is a line break.

1. **Block comments and blank lines go to the following node.** For a mapping entry that is the key. Before the first entry of a block collection they go to the first key or the first element, never to the collection itself (a block collection has no line of its own); a flow collection that starts on its own line takes them itself.
   `# about a⏎a: 1` gives the key `a` a block comment `" about a"`; `k:⏎  # c⏎  [x, y]` gives the flow sequence the comment.
2. **An inline comment goes to the node that ends on its line**: the value in `a: 1 # c`; the key when the value starts on the next line (`a: # c⏎  b: 1`: the comment belongs to `a`, so a printer can write `a: # c` back); a flow collection after its closing bracket; an element of a flow collection after it (`[a, # c`); a block scalar after its header (`a: |  # c`); in a block collection, the last entry of its last line. An inline comment with no node on its line (`- # c`, `--- # c`, `%YAML 1.2 # c`) is a block comment of the next node. A comment after `a:` with no value (`a: # c⏎# d⏎b: 1`) is inline on `a`; the empty value takes nothing, so `# d` goes to `b`. The column of the `#` keeps the spacing before an inline comment.
3. **End comments go to the enclosing collection.** A block collection takes the own-line comments after its last entry from the start of the pending ones, while their column is at least the column of its entries (`a:⏎  b: 1⏎  # end of a's mapping⏎# about c⏎c: 2`: the first belongs to the mapping of `a`, the second, dedented, is a block comment of `c`). A sequence written at the column of its key (`key:⏎- a⏎# about next⏎next: 1`) owns only comments indented *more* than its dashes, so `# about next` goes to `next`. A flow collection takes everything before its closing bracket. A document takes the comments after its root as end comments of the root node (also for a scalar root).
4. **Blank lines** (a line with nothing, or white space only, between nodes) are kept, in order, as `BlankLine` items among the block or end comments around them. Blank lines at the start of a document go to its first node, those at the end to its root as end comments. Blank lines inside a quoted or plain scalar are part of its value, and so are those after a block scalar with `+` (keep); after a block scalar with clip or strip they are blank lines of the next node.
5. **Documents and edge cases.** A comment after `---`, comments before `---`, and comments between `%` directives and the first node go to the first node of the document. Comments before the `---` of the next document end the previous one (they are end comments of its root); comments after a `...` start the next document; comments after the last `...` are end comments of the last document. Comments before a written `---` and after the last `...` are remembered as standing outside the markers, so the printer puts them back there (equality of comments ignores this). An empty document (`---` and nothing else) takes the comments before its end as block comments of its empty root. In `a:⏎  # between⏎  b: 1` the comment is a block comment of the first key of the nested mapping. In a flow collection each element follows the same rules: own line before it is a block comment, after it inline, before the closing bracket an end comment.
6. **Aliases do not carry comments.** An alias is the one shared node, so an occurrence cannot have comments of its own: the comments around an alias stay pending and go to the next node (or become end comments of the enclosing collection) rather than being lost.

A stream without documents (only comments and blank lines, or nothing) is an empty null node for `parseYaml`, with everything in the stream as its block comments. `parseManyYamls` returns no document, so there the comments are dropped (`CommentRobustnessSuite` lists the three suite cases).

### Printing

The printer writes a node that has a presentation the way it was written; a node without one (built in code) is written as before. `SerializerImpl` puts each node's `Presentation` on its events (`NodeEventMetadata.presentation`), and `PresenterImpl` uses it:

- **Scalars:** plain, single-quoted, double-quoted, `|` and `>` as written (a single-quoted scalar that holds a line break or a control character becomes double-quoted; a folded scalar with a line that starts with white space becomes literal). A block scalar keeps its indentation indicator; chomping is derived from the value, so it is `-`, clip or `+` as the value needs. A written `!!str` stays. An empty plain value prints as nothing (`a:`, `-`).
- **Collections:** flow stays flow, written in one line (`[a, b]`, `{a: 1}`; spacing inside is normalised). The indentation of each block collection is its recorded step (default 2); step 0 is a sequence at the column of its key, and the gap after a dash is step minus one.
- **Documents:** `---` and `...` are written when the root node was written with them, each on its own line. A document whose root is a parsed empty node is written as nothing but its markers and comments.
- **Comments:** block comments and blank lines at the node's indentation before its line; inline comments after the node, in the recorded column (at least one space); end comments after the last entry of the collection at its indentation, and after the root. The block comments of the first entry of a collection that starts on the line of a dash are written before the dash. Blank lines right after a `|+` scalar are not written, because they would become part of its value.

**`PrintSettings.withSourceStyle(false)`** (#27) leaves the `Presentation` out: `SerializerImpl` gives every node an empty one, so the printer writes it as a node built in code, which is the 0.3.x output. Anchors, aliases, custom tags and a core tag that the plain value would not resolve to (`!!float 1`) stay, because they are not style. Nulls are written as `!!null` however they were spelled, so a mapping with two differently spelled null keys (`null: 1`, `~: 2`) does not read back with the setting off. No document marker is written; several documents need a `---` between them.

Known limits (not goals of byte identity): a flow collection that holds a comment or a blank line anywhere inside is written in block style, with the comments around it moved inside; what follows `---` on its line (`--- # c`, `--- a`) is written on the next line; directives are not written; a `...` without a document before it is not written; the last line always ends with a line break; the line width of a folded scalar and the content indentation of a block scalar (always 2 past its parent unless an indicator says otherwise) are not reproduced; with comments off nothing is printed. Parsed nodes now print in their source style: `Node.asYaml` of a parsed `[a, b]` is `[a, b]`, not a block sequence.

## Iso tests

Two layers:

1. **Semantic:** `parse(print(parse(x))) == parse(x)` with position-free, presentation-free equality. Inputs: every valid yaml-test-suite case that passes, and the LinkML corpus used by the benchmarks. Needs only position-free equality. Catches printer/parser disagreements such as bug 2 automatically.
2. **Faithful:** with the comment setting on, `print(parse(x)) == x` for a curated corpus written in common styles (Compose files, Kubernetes manifests, CI configs, with comments and blank lines). Plus `parse(print(parse(x)))` equal to `parse(x)` *including* presentation. Byte identity for arbitrary input is not a goal (odd spacing inside flow collections, `key:   value`, trailing spaces). Needs ordered mappings, presentation and comments.

## Decisions

Taken on 2026-12-21. They override any open option elsewhere in this document.

### Parse settings

A new **`ParseSettings`** carries every parsing option. It is a `final class` with `withX` methods, not a case class, so options can be added later without breaking binary compatibility (the lesson from `YamlConfig`). It is passed like `LoadSettings` is today: an implicit parameter with a default, on `parseYaml`, `parseManyYamls` and `as[T]`.

| Option | Default | Alternatives |
|---|---|---|
| Comments (with blank lines) | off | on |
| Duplicate keys | **error** | keep last |
| Several documents in `parseYaml` | **error**, the message points to `parseManyYamls` | keep first, keep last |
| Merge keys `<<` | **on** | off (strict YAML 1.2 core schema) |
| Maximum nesting depth | **50** (as snakeyaml) | any limit |
| Maximum aliases to collections per document | **50** (as snakeyaml) | any limit |

Each default is documented in the scaladoc and the docs site. The behaviour changes against 0.3.x go into the release notes: duplicate keys and multi-document input to `parseYaml` now fail, `<<` merges, and documents nested deeper than 50 levels fail.

### Node model

- **Mappings:** `VectorMap` behind the unchanged `Map[Node, Node]` type; insertion order kept by every constructor.
- **Aliases:** an alias still resolves to the anchored node itself (one shared object). The anchor name is kept in the node's presentation. The printer writes `&a` on the first occurrence and `*a` whenever it meets the same object (by reference) again. Decoders, `NodeVisitor` and user pattern matches see no change.
- **Equality:** content only (tag, value, children), ignoring positions and presentation, with presentation in one `presentation` field per node. Map lookups with user-built keys, duplicate-key detection (`a` and `"a"` are the same key) and comparisons in tests depend on it. A separate exact comparison (e.g. `sameAs`) also compares presentation, for the faithful iso tests.

### Derivation

- **Enums and sealed families of case objects are written as their names by default** (`YamlConfig.withEnumAsStrings` becomes the default). That fixes the data loss in [TODO.md](TODO.md). The change belongs on the `hearth-derivation` branch, not in the parser work.

### Batch 2 (taken on 2026-12-22)

State at the start of batch 2 (`main` after the batch-1 merge): **354 of 402 suite cases pass**, 9 produce the wrong events, 37 reject valid input, 2 accept invalid input, none crash. Every failing case is in group B (8) or D (40). The goal of batch 2 is all of them, plus the items below.

**Tags.**

- A verbatim tag is its content: `!<tag:yaml.org,2002:str>` is the URI `tag:yaml.org,2002:str`, `!<!bar>` is the local tag `!bar`. The parser emits the resolved tag (as `test.event` expects), never the `!<…>` wrapper.
- `!!name` and `%TAG` handles resolve to the full URI in the parser. A URI in the core schema (`Tag.coreSchemaValues`) becomes a `CoreSchemaTag`; every other URI, including the YAML 1.1 types (`binary`, `set`, `omap`, `pairs`, `timestamp`, `merge`), becomes `CustomTag(uri)`. `Tag`'s shape does not change.
- The printer writes the shortest form that reads back as the same URI: `!!name` for `tag:yaml.org,2002:name`, a local tag (`!foo`) as written, any other URI as `!<uri>`.
- The non-specific tag `!` is resolved by the composer to `str` on a scalar, `seq` on a sequence and `map` on a mapping, whatever the scalar's value (`! 12` is the string `12`). The events keep `<!>`.
- The composer keeps the tag written on a collection (`!!set {a, b}` is a `MappingNode` tagged `tag:yaml.org,2002:set`; `!foo [1]` keeps `!foo`). Untagged collections keep `seq`/`map`.
- Decoding into `Any` (and every decoder that matches on `Tag.map`/`Tag.seq`) falls back to the node's shape when a collection carries another tag and no constructor is registered for it in `LoadSettings`. That keeps 0.3.x behaviour, where the composer dropped such tags.

Rules settled while implementing the scanner and parser side (#21, group B done):

- A tag ends at white space, at the end of the input and, in a flow collection, at `,`, `]` or `}`; so `[!!str, a]` and `{a: !!str, b: c}` tag empty nodes. Anything else directly after a verbatim tag is an error, and so are `!<>`, `!<!>` and a handle without a suffix (`!!`, `!e!`).
- Percent escapes are decoded as UTF-8 in every shorthand suffix, the primary handle included; `+` is a plus. A verbatim tag is not decoded (the spec delivers it as it is).
- A node has at most one tag; an alias has none. A handle has at most one `%TAG` directive per document.

Rules settled for the node model and the printer (#19, #20 done):

- In a shorthand the printer percent-encodes what a suffix cannot hold (`!a%20b`, and `!e%21a` for the local tag `!e!a`, which would otherwise be a handle). Verbatim tags are not decoded on reading, so a URI with white space or `>` in it (only a `%TAG` suffix with escapes can make one) has no exact form and is written encoded.
- A tagged plain scalar keeps its plain style (`!foo 12`), and a tagged empty node is written as its tag alone (`a: !foo`, as a key `!foo : x`).
- `!` leaves no trace in the node except `explicitTag`: `! 12` prints as `!!str 12`, `! [1]` as `!!seq [1]`.
- In `forAny` a constructor registered in `LoadSettings` for a collection's tag comes first, then the shape. A scalar with an unknown tag is still an error.

**Keys.**

- Explicit keys (`? k`), collections as keys (block and flow), and empty keys (`: v`, `{ : v }`) are all supported, following the YAML 1.2.2 productions. An empty key composes to the empty null scalar (`ScalarNode("", !!null)`), as an empty value does.
- Duplicate-key detection applies to every key, including collections and the empty key (`: a⏎: b` has a duplicate key under the default policy; the suite compares events, so the case still passes).
- The printer writes a non-scalar key with `?` in block style and in flow position when the collection is written in flow; both read back.

Rules settled while implementing explicit block keys (#22, group D1 done):

- The scanner turns a `?` followed by a blank into a `MappingKey` token, and a `:` with no simple key before it into a bare `MappingValue`; both open a block mapping when they are deeper than the current indentation, and both need a place where a key may start. A `:` without a key before it starts an entry with an empty key (#24).
- A compact collection after `?` or an explicit `:` (`? - a`, `: b: c`) is indented by the white space before it, so a tab there means that none can start on that line (`?\tkey:` is an error, `?\tkey` is not).
- A key is parsed like a value: any node, also a block sequence at the column of the `?`. An explicit key without a `:` has an empty value.
- Printing: a parsed collection key starts on the line of the `?` when it was indented by two columns or more (`? - a`), and so does its value after the `:`; nodes built in code keep the 0.3.x layout (`?`, then the collection on the next lines). A scalar key is written as an implicit key, except when it is longer than 1000 characters. The comments before an entry are written before its `?`.

Rules settled for empty keys (#24, group D3 done; all 402 suite cases pass):

- A `:` where an entry can start, with no key before it, has the empty node as its key, which resolves to `ScalarNode("", !!null)` (or keeps its anchor and tag: `!!str : a`). `? a⏎: b⏎: c` is two entries.
- Two empty keys in one mapping are duplicates. `null: ` and `~: ` are other keys, because equality is by tag and value.
- With comments on, an empty key takes the comments before its entry, unlike an empty value, which passes them on. The printer writes a parsed empty key as nothing (`: v`, `{: v}`), one built in code as `!!null "": v`.
- `KeyFuzzSuite` generates random documents from pieces of keys, tags, anchors and comments and checks the round trip (`-Dyaml-fuzz.count=N` for a longer run).

Rules settled for keys and flow collections (#23, group D2 done):

- A flow collection is a simple-key candidate like a scalar: `[a, b]: c` in block context and inside a flow sequence needs the whole key on one line and within 1024 characters; inside a flow mapping neither limit applies. While a candidate is open the scanner holds its tokens back from the parser, so the nesting limit is reported once the candidate closes or is dropped.
- Inside a flow collection `? ` makes what follows the key of that entry, not a pair of its own (`{? a : b}` is one entry, while in block context `? a: b` has the mapping `{a: b}` as its key). A second `?` before the `:` is an error, and so is a `?` directly before a flow indicator.
- An entry of a flow mapping may lack its value whatever its key is: `{[a]}` is `{[a]: null}` (batch 1 left the value out of the events).
- A key written in flow style is printed as an implicit key (`[a, b]: c`), with `?` when it is longer than 1000 characters; a flow collection with a comment inside is printed in block style, after a `?`.

**Documents.**

- An empty or comment-only stream (zero documents): `parseYaml` returns `Right(ScalarNode("", !!null))`; with comments on, the comments of the stream are in that node's presentation, so a comment-only file round-trips. `parseManyYamls` returns `Nil` (the comments of a comment-only stream are dropped there; document it).
- `%YAML 1.x` is parsed as 1.2 for every x, without a warning for x > 2 (documented; there is no warning channel) and without the rules of 1.1 for x = 1 (#28). `%YAML` with a major version other than 1 is an error. Two `%YAML` directives for one document are an error.

**Merge keys** (`<<`), on by default, off with `ParseSettings.withMergeKeys(false)`:

- The value of `<<` is an alias to a mapping, an inline mapping, or a sequence of those. Anything else is an error.
- A key written in the mapping wins over a merged one, wherever it stands. In `<<: [*a, *b]` the earlier mapping wins. Merged keys never count as duplicates; two explicit `<<` in one mapping is a duplicate key.
- **Order:** merged entries come first, in the order of the merged mappings, then the mapping's own entries in source order (as PyYAML, SnakeYAML and Jackson). The spec (the YAML 1.1 merge type) leaves order open.
- A merge key is a plain `<<` or one tagged `!!merge`; a quoted `"<<"` is an ordinary key. Merging counts against the alias limit like any alias.
- The result is the expanded mapping. Printing a node built by a merge writes the expanded entries; the printer does not reconstruct `<<` (documented; faithful iso inputs avoid `<<`).
- With merge keys off, `<<` is an ordinary string key.

Rules settled while implementing them (#25 done; tests in `MergeKeySuite`):

- A key that the mapping overrides is one of its own entries, so it stands in its source position, not in that of the merged entry (PyYAML and SnakeYAML put it where the merged entry was).
- Any scalar tagged `!!merge` is a merge key; `!!str <<` and `! <<` are not. An ordinary `"<<"` next to a merge key is no duplicate of it. With `DuplicateKeys.KeepLast` the last of two merge keys counts.
- `<<: []` merges nothing; `<<:` without a value is an error.
- With comments on, the comments on a `<<` entry go on to the next node, as those around an alias do. Merged entries are the nodes of the merged mapping, so they bring their own comments along, once for each merge.
- The printer writes `*name` for a merged value that has an anchor (it is the same object). A `<<` key in a node built in code is written as `"<<"`, so that it reads back as an ordinary key. A plain `<<` that was parsed with merge keys off is written plain, so a document read that way round-trips unchanged.

**Printing.** A new `PrintSettings`, built like `ParseSettings` (a `final class` with `withX` methods and `PrintSettings.default`), passed as an implicit parameter with a default to `Node.asYaml` and `T.asYaml`. Its first option, `withSourceStyle(on: Boolean)` (default on), chooses between writing a parsed node in its source style (presentation, comments) and the 0.3.x output (block collections, plain scalars where they read back, no comments).

**Comments.** Fix the batch-1 limits: a comment before the first `---` is written before it; blank lines at the start and end of a document and between documents are kept; comment-only streams round-trip (above).

## Roadmap

The parser and composer are small and mostly sound. Their problems are specific: no explicit or collection keys, no end-of-stream check, recursion, the empty-node tag. Those are each a focused change.

The scanner is where the design is wrong. Items 1–5 are not bugs that can be fixed one at a time: they are missing infrastructure. An agent loop working case by case would add more special cases to the six skip helpers and five folding routines, and each fix would risk the cases that pass by accident today. So: rewrite the scanner, patch the rest.

1. **Group A**, independent of everything else: keep tags on empty nodes, emit no `!!null` for untagged ones, adjust the composer.
2. **Characters and reader.** Introduce YAML character classes (one place, spec production names), a reader with a real EOF sentinel, and CR/CRLF/LF handled in one function. Fixes bugs 4, 11, 17, 21, 23 and the lone-CR consumption bug; the base for group F1.
3. **Scanner rewrite**, following the spec's productions and libyaml's simple-key table: one possible simple key per flow level with the 1024 limit, one line-folding routine shared by all scalar styles, block scalar indentation auto-detection that looks at leading empty lines, chomping done once. Groups E2, E1, G, F2. Design the key table so the `?` token fits in later, but leave group D for the end. Keep Plokhotnyuk's fast paths (bulk skipping of plain-scalar runs, no intermediate collections), since the perf gate measures against them.
4. **Parser:** require `StreamEnd` after the last document; accept `%YAML`, ignore unknown directives (group C).
5. **Composer:** iterative instead of recursive, with the nesting-depth limit from `ParseSettings`; catch non-`YamlError` throwables at the API boundary.
6. **Node model and `ParseSettings`:** ordered mappings, presentation, content-only equality, duplicate keys and multi-document policies, all in one release.
7. **Semantic iso tests.**
8. **Comments** behind the parser setting, then faithful iso tests. Later: `@comment` in derivation. Done.
9. **Merge keys** (on by default) and the alias and depth limits, all in `ParseSettings`.
10. **Uncommon features:** groups B and D (the `?` token, explicit, empty and collection keys, key productions in the parser), then what is left of F3.

Throughout: the ratchet (`loop/ratchet.txt`) must not lose a case, and `perf/gate.sh` must pass at every step.
