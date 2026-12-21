package org.virtuslab.yaml
package parser

/** Invalid flow collections, and nothing but `StreamEnd` after the last document (#7, bug 13). */
class FlowAndStreamEndSuite extends BaseYamlSuite {

  private def rejected(yaml: String)(implicit loc: munit.Location): Unit =
    assert(parseManyYamls(yaml).isLeft, s"accepted: ${yaml.replace("\n", "\\n")}")

  private def accepted(yaml: String)(implicit loc: munit.Location): Unit =
    assert(
      parseManyYamls(yaml).isRight,
      s"rejected: ${yaml.replace("\n", "\\n")}: ${parseManyYamls(yaml)}"
    )

  test("bug 13: nothing may follow the last document") {
    rejected("[a] ]")
    rejected("---\n[ a, b, c ] ]\n")
    rejected("{a: b} }")
    rejected("a: b\n]")
    rejected("---\n[\nsequence item\n]\ninvalid item\n")
    rejected("a\n# c\nb")
  }

  test("bug 13: the event stream ends in an error, not in a truncated stream") {
    assert("[a] ]".events.isLeft)
    assert("---\n[a]\n]".events.isLeft)
  }

  test("documents and markers are still accepted") {
    accepted("a")
    accepted("---\na\n...\n---\nb\n")
    accepted("a\n...\nb\n")
    accepted("a\n...\n...\n")
    accepted("--- a\n--- b\n")
    accepted("%TAG !e! tag:example.com,2000:\n---\n!e!x a\n")
    accepted("--- a\nb\n")    // one folded scalar
    assert("".events.isRight) // the composer decides what an empty stream means
    assert("# only a comment\n".events.isRight)
  }

  test("a flow collection inside a block collection is indented more than the block") {
    rejected("---\nflow: [a,\nb,\nc]\n")
    rejected("k: {\nk\n:\nv\n}")
    rejected("- [a,\nb]")
    rejected("a:\n  b: [x,\n  y]\n")
    accepted("flow: [a,\n  b,\n  c]\n")
    accepted("- [a,\n b]\n")
    accepted("a:\n  b: [x,\n   y]\n")
  }

  test("a top-level flow collection may use column 0") {
    accepted("[a,\nb,\nc]")
    accepted("---\n[\nsequence item\n]\n")
    accepted("{\na: b,\nc: d\n}")
  }

  test("an implicit key in a flow sequence is on one line") {
    rejected("---\n[ key\n  : value ]\n")
    rejected("[ \"key\"\n  :value ]")
    rejected("[ 'key'\n  : value ]")
    accepted("[ key: value ]")
    accepted("[ \"key\":value ]")
  }

  test("a key in a flow mapping may span lines") {
    accepted("{ a\n  : b }")
    accepted("{ \"foo\"\n  : bar }")
    accepted("{ multi\n  line\n  : b }")
  }

  test("a lone `-` in a flow collection is not a scalar") {
    rejected("[-]")
    rejected("- [-, -]")
    rejected("[a, -]")
    rejected("{a: -}")
    rejected("[- a]")
    accepted("[-a]")
    accepted("[a-]")
    accepted("[-1, -x, --]")
  }

  test("flow collection syntax errors") {
    rejected("[a b: c d: e]\n]")
    rejected("[a, b")
    rejected("{a: b")
    rejected("[a, b}")
    rejected("[ a, b ] # ok\nx")
    rejected("[a] # c\n]")
    rejected("[a b, c")
  }
}
