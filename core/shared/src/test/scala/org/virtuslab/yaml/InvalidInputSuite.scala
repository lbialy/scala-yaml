package org.virtuslab.yaml

/** Inputs the YAML spec rejects (group F3 of the yaml-test-suite, PARSER.md bugs 12 and 19). */
class InvalidInputSuite extends munit.FunSuite {

  private def rejected(text: String)(implicit loc: munit.Location): Unit =
    assert(text.asNode.isLeft, s"expected an error for ${text.replace("\n", "\\n")}")

  private def accepted(text: String)(implicit loc: munit.Location): Unit =
    assert(text.asNode.isRight, s"expected ${text.replace("\n", "\\n")} to parse")

  test("a node cannot have two anchors") {
    rejected("top: &a\n  &b val\n")
    rejected("&a &b x")
    rejected("- &a &b [x]")
    accepted("top1: &node1\n  &k1 key1: val1\n") // the second anchor is the key's
    accepted("- &a x\n- &b y\n")
  }

  test("the lines of a multi-line quoted scalar are indented more than the block") {
    rejected("---\nquoted: \"a\nb\nc\"\n")
    rejected("quoted: 'a\nb'\n")
    rejected("- \"a\nb\"\n")
    rejected("k: [\"a\nb\"]\n")
    accepted("quoted: \"a\n  b\n  c\"\n")
    accepted("- 'a\n  b'\n")
    accepted("\"a\nb\"\n") // a document root has no enclosing block
    accepted("a:\n  b: \"x\n\n    y\"\n")
  }

  test("a comma ends no tag in block context (U99R)") {
    rejected("- !!str, xxx\n")
    accepted("- !!str xxx\n")
  }

  test("bug 19: # needs white space before it") {
    rejected("a: b#c\n#d\n".replace("b#c\n#d", "'b'#c"))
    rejected("key: \"a\"#c\n")
    accepted("a: b#c\n") // part of a plain scalar
    accepted("a: b #c\n")
  }

  test("bug 12: reserved indicators cannot start a plain scalar") {
    rejected("a: @b\n")
    rejected("a: `b\n")
    rejected("- @x\n")
    accepted("a: b@c\n")
    accepted("a: \"@b\"\n")
  }

  test("invalid escapes and block scalar headers") {
    rejected("a: \"\\q\"\n")
    rejected("a: |0\n  x\n")
    rejected("a: \"\\x4\"\n")
    accepted("a: \"\\x41\\u0041\\n\"\n")
  }

  test("a single-quoted scalar can hold what a double-quoted one escapes") {
    accepted("a: 'it''s \\q'\n")
  }
}
