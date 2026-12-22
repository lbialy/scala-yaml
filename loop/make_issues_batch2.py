#!/usr/bin/env python3
"""Create the batch-2 loop tickets on lbialy/scala-yaml and turn triage issues #19 and #20 into tickets.

Run once, from the maintainer's account: python3 loop/make_issues_batch2.py [--dry-run]
New tickets get the next free numbers; the script expects them to be #21-#28 and stops otherwise.
"""
import json
import subprocess
import sys

REPO = "lbialy/scala-yaml"
P = "https://github.com/lbialy/scala-yaml/blob/main/PARSER.md"
B2 = f"[Decisions: batch 2]({P}#batch-2-taken-on-2026-12-22)"
DRY = "--dry-run" in sys.argv

COMMON = """- `sbt +core/test` and `sbt scalafmtCheckAll` pass; `coreJS/test` and `coreNative/test` pass at the end of the ticket.
- No ratcheted suite case regresses; newly passing cases are added with `-Dyaml-suite.ratchet=update` and committed.
- `perf/gate.sh --profile gate` passes against the session baseline.
- Unit tests in `core` cover the new behaviour, not only suite cases.
- The closing comment gives the suite counts before and after (per status and per group), the newly passing ids, the gate verdict and the test counts."""


def body(goal, read, done, blocked=()):
    s = f"## Goal\n\n{goal}\n\n## Read\n\n{read}\n\n## Done when\n\n{done}\n{COMMON}\n"
    if blocked:
        s += "\n## Blocked by\n\n" + "".join(f"- #{b}\n" for b in blocked)
    return s


def gh(*args, input=None):
    if DRY:
        print("gh", *args, "\n" + (input or "") + "\n" + "-" * 60)
        return "https://github.com/x/y/issues/0"
    return subprocess.run(["gh", *args], input=input, text=True, capture_output=True, check=True).stdout.strip()


TICKETS = [
    (21, "Group B: tags in the scanner and parser", body(
        "Make the event stream right for every tag form: the non-specific tag `!` (events keep `<!>`), verbatim tags "
        "`!<…>` emitted as their content, `!!` and `%TAG` handles resolved to the full URI, and tags directly before a "
        "flow indicator or on an empty node inside a flow collection (`[!!str]`, `{a: !!str, b: c}`, `!!str : bar`).\n\n"
        "Cases (group B): 52DL 7FWL 8MK2 EHF6 FH7J S4JQ UGM3 WZ62. SnakeYAML Engine fails WZ62: use the spec there.\n\n"
        "Scanner and parser only; `compose/` is not open in this ticket (the composer side is #19 and #20).",
        f"- {B2}, \"Tags\"\n- [Test-suite failures]({P}#test-suite-failures-grouped-by-root-cause), group B\n"
        "- YAML 1.2.2 §6.8.2 (tag directives), §6.9.1 (node tags)",
        "- All eight group B cases pass.\n- Unit tests for each tag form in events, including a `%TAG` handle "
        "redefined between documents.")),
    (22, "Group D1: explicit keys in block context", body(
        "Support explicit keys (`? key` / `: value`) in block mappings: the `?` indicator in the scanner and its key "
        "table, the parser's explicit-key productions, compact sequences and mappings after `?` and `:`, block scalars "
        "and collections as keys, comments and anchors between `?` and `:`, a `?` with no `:` (empty value), and tabs "
        "after `?` (Y79Y/006 and /008 must be rejected).\n\n"
        "Cases (group D1): 2XXW 35KP 5WE3 6PBE 7W2P A2M4 GH63 JTV5 KK5P L94M M5DY RR7F RZP5 S9E8 V9D5 X8DW XW4D ZWK4 "
        "Y79Y/006 Y79Y/008.\n\n"
        "Collection keys must compose: a `MappingNode` key may be any node (duplicate detection by content applies). "
        "`compose/` may change. Post a plan before changing code. The scanner is the hot path: keep the gate green.",
        f"- {B2}, \"Keys\"\n- [Reservations 5 and 6]({P}#5-implicit-keys-use-a-token-queue-not-the-specs-rules)\n"
        "- YAML 1.2.2 §8.2.2 (block mappings: `ns-l-block-map-explicit-entry`)\n"
        "- `~/docs/reference/snakeyaml-engine-3.2-sources.jar`: `ScannerImpl.fetchKey`, `ParserImpl` block mapping states",
        "- All twenty group D1 cases pass.\n- `parseYaml` of an explicit collection key gives a `MappingNode` whose key "
        "is that collection; the printer writes it back with `?` and it reads back equal (semantic iso).")),
    (23, "Group D2: flow collections as keys, `?` inside flow", body(
        "Support flow collections as implicit keys in block and flow context (`[a, b]: c`, `{a: b}: c`, nested), "
        "explicit `?` entries inside flow collections, a single-pair mapping inside a flow sequence (`[? foo bar : baz]`, "
        "`[a: b]`), and JSON-like keys followed by an adjacent `:` (`[\"JSON like\":adjacent]`, `[{JSON: like}:adjacent]`).\n\n"
        "Cases (group D2): 4FJ6 6BFJ 9MMW CT4Q DFF7 LX3P Q9WF SBG9 X38W M2N8/01.\n\n`compose/` may change.",
        f"- {B2}, \"Keys\"\n- YAML 1.2.2 §7.4 (flow collections: `ns-flow-pair`, `c-ns-flow-pair-json-key-entry`, "
        "implicit keys limited to one line and 1024 characters)",
        "- All ten group D2 cases pass.\n- A flow-collection key round-trips through the printer.", (22,))),
    (24, "Group D3: empty keys", body(
        "Support empty keys: `: value` at the start of a block mapping entry, `{ : v }` and `[ : v ]` in flow, "
        "anchors and tags on an empty key (`&a : a`), and an empty key with an empty value (`:` alone). An empty key "
        "composes to `ScalarNode(\"\", !!null)`; duplicate detection applies to it (two empty keys are a duplicate "
        "under the default policy).\n\n"
        "Cases (group D3): 2JQS 6M2F NHX8 NKF9 S3PD SM9W/01 UKK6/00 M2N8/00 FRK4 PW8X.\n\n"
        "SnakeYAML Engine fails most of these: follow the spec. `compose/` may change. Post a plan before changing code.",
        f"- {B2}, \"Keys\"\n- YAML 1.2.2 §8.2.2 (`ns-l-block-map-implicit-entry` with an empty key: "
        "`e-node` before `c-l-block-map-implicit-value`), §7.4.1 and §7.4.2 (empty keys in flow)",
        "- All ten group D3 cases pass; the suite has no failing case left in B, D1, D2 or D3, or each remaining one "
        "is explained in the closing comment.\n- The printer writes an empty key so that it reads back.", (23,))),
    (25, "Merge keys", body(
        "Implement merge keys (`<<`), on by default, with `ParseSettings.withMergeKeys(false)` to turn them off, "
        "exactly as decided in PARSER.md: alias, inline mapping or a sequence of them as the value; explicit keys win; "
        "earlier mappings in a sequence win; merged entries first, then the mapping's own entries in source order; "
        "merged keys are not duplicates; `!!merge` tag; quoted `\"<<\"` is an ordinary key; merging counts against the "
        "alias limit; the printer writes the expanded mapping.\n\n"
        "The suite does not test merge keys (YAML 1.1 type): write the tests from the YAML 1.1 merge type's examples "
        "and the decisions. `compose/` may change. Post a plan before changing code.",
        f"- {B2}, \"Merge keys\"\n- [Which YAML features matter]({P}#which-yaml-features-matter) (Compose, GitLab CI)",
        "- Tests cover: single alias, sequence of aliases (precedence), inline mapping, explicit override before and "
        "after `<<`, nested merges (a merged mapping that itself merges), `!!merge`, quoted `\"<<\"`, invalid values "
        "(scalar, sequence of scalars) as errors, merge keys off, the alias limit, and key order.\n"
        "- A Compose-style file with `x-defaults: &d` and `<<: *d` decodes into case classes.", (20, 24))),
    (26, "Comments and documents: remaining gaps", body(
        "Close the comment and document gaps batch 1 left: a comment before the first `---` is printed before it; "
        "blank lines at the start and end of a document and between documents are kept; an empty or comment-only "
        "stream gives `Right(ScalarNode(\"\", !!null))` from `parseYaml`, carrying the stream's comments when "
        "comments are on, and `Nil` from `parseManyYamls`. Comment-only suite streams (8G76, 98YD, QT73) round-trip "
        "with comments on.\n\n`compose/` may change.",
        f"- {B2}, \"Documents\" and \"Comments\"\n- [Comments]({P}#comments) and [Printing]({P}#printing): the known limits",
        "- `FaithfulIsoSuite` gains files that exercise each fixed limit (a header comment above `---`, blank lines "
        "between documents, a comment-only file) and stays byte-identical.\n- `parseYaml(\"\")`, `parseYaml(\"# c\\n\")` "
        "and `decodeYaml[Option[Int]](\"\")` have tests.\n- The Printing section of PARSER.md lists only the limits "
        "that remain.", (25,))),
    (27, "PrintSettings and the source-style switch", body(
        "Add `PrintSettings` (a `final class` with `withX` methods and `PrintSettings.default`, like `ParseSettings`), "
        "passed as an implicit parameter with a default to `Node.asYaml` and `T.asYaml`. First option: "
        "`withSourceStyle(on: Boolean)`, default on. Off gives the 0.3.x output for parsed nodes: block collections, "
        "plain scalars where they read back, no comments, no `---` unless needed. Document it in the scaladoc.\n\n"
        "Post a plan before changing code.",
        f"- {B2}, \"Printing\"\n- [Printing]({P}#printing)",
        "- Tests show the same parsed node printed both ways, including flow collections, quoted scalars, comments "
        "and block scalars; nodes built in code print the same either way.\n"
        "- The four test expectations changed in #17 have a source-style-off counterpart matching their old output.",
        (26,))),
    (28, "%YAML versions", body(
        "`%YAML 1.x` with x > 2 is parsed as 1.2 without a warning; `%YAML` with a major version other than 1 is an "
        "error; two `%YAML` directives for one document are an error. Document the behaviour in the scaladoc of "
        "`parseYaml`. Scanner and parser only.",
        f"- {B2}, \"Documents\"\n- YAML 1.2.2 §6.8.1 (YAML directives)",
        "- Tests for `%YAML 1.1`, `1.2`, `1.3`, `2.0`, a malformed version and a repeated directive.")),
]

TRIAGE = {
    19: ("Tags in the Node model and the printer: verbatim and resolved URI tags round-trip", body(
        "Represent resolved tags in `Node` as decided (verbatim `!<x>` is `x`; core schema URIs are `CoreSchemaTag`; "
        "other URIs, including the YAML 1.1 types, are `CustomTag(uri)`), and make the printer write the shortest form "
        "that reads back as the same URI (`!!name`, a local `!foo`, otherwise `!<uri>`).\n\n"
        "Found in batch 1 (#15): seven passing suite cases do not round-trip in the semantic iso test because a "
        "verbatim tag keeps its `!<…>` wrapper and resolved URIs print differently: 565N 6CK3 6WLZ 9WXW CC74 P76L "
        "Z9M4 (listed in `IsoSuite.knownExceptions`).\n\n`compose/` may change.",
        f"- {B2}, \"Tags\"\n- [Iso tests]({P}#iso-tests)",
        "- The seven ids are removed from `IsoSuite.knownExceptions` and round-trip.\n- Printer tests for each tag "
        "form (core, `!!binary`, local, `%TAG`-resolved URI, verbatim).", (21,))),
    20: ("Composer: keep collection tags, resolve `!`, decoder fallback by shape", body(
        "Keep the tag written on a collection (`!!set {a, b}`, `a: !seq⏎  - 1`); resolve the non-specific tag `!` to "
        "`str`/`seq`/`map` by node kind, whatever the scalar's value; and make decoding into `Any` (and any decoder "
        "that matches on `Tag.map`/`Tag.seq`) fall back to the node's shape when a collection has another tag and no "
        "constructor is registered for it, so 0.3.x behaviour is kept.\n\n"
        "Found in batch 1 (#15): UKK6/02 (`!` on an empty scalar) is in `IsoSuite.knownExceptions`.\n\n"
        "`compose/` may change.",
        f"- {B2}, \"Tags\"",
        "- UKK6/02 is removed from `IsoSuite.knownExceptions` and round-trips.\n- Tests: a tagged collection keeps its "
        "tag; `decodeYaml[Any]` and `decodeYaml[Map[String, Int]]` of `!!set`/`!custom` collections still work; a "
        "constructor registered for a collection tag in `LoadSettings` is used; `! 12` is a string.", (19,))),
}


def main():
    for n, title, b in TICKETS:
        url = gh("issue", "create", "-R", REPO, "--title", title, "--label", "loop:ready", "--body-file", "-", input=b)
        got = int(url.rsplit("/", 1)[1])
        print(f"#{n} -> {url}")
        if not DRY and got != n:
            sys.exit(f"expected #{n}, got #{got}: fix the Blocked-by numbers before going on")
    for n, (title, b) in TRIAGE.items():
        gh("issue", "edit", str(n), "-R", REPO, "--title", title, "--body-file", "-",
           "--add-label", "loop:ready", "--remove-label", "loop:triage", input=b)
        print(f"#{n} turned into a ticket")


if __name__ == "__main__":
    main()
