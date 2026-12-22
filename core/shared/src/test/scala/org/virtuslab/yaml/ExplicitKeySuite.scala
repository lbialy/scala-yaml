package org.virtuslab.yaml

import org.virtuslab.yaml.Node.{MappingNode, ScalarNode, SequenceNode}
import org.virtuslab.yaml.internal.load.parse.EventKind
import org.virtuslab.yaml.internal.load.parse.EventKind._

/** Explicit keys (`? key`, `: value`) in block mappings: events, nodes, printing, comments. */
class ExplicitKeySuite extends BaseYamlSuite {

  private def parse(text: String, comments: Boolean = false): Node =
    parseYaml(text)(ParseSettings.default.withComments(comments))
      .fold(e => fail(s"parse failed: ${e.msg}\n$text"), identity)

  private def print(node: Node): String = node.asYaml.replace(System.lineSeparator(), "\n")

  private def s(value: String): Node  = ScalarNode(value)
  private def seq(nodes: Node*): Node = SequenceNode(nodes: _*)
  private def map(es: (Node, Node)*)  = MappingNode(es: _*): Node
  private val empty: Node             = ScalarNode("")
  private def rejected(text: String)(implicit loc: munit.Location): Unit =
    assert(parseYaml(text).isLeft, s"accepted: $text")

  private def same(text: String)(implicit loc: munit.Location): Unit = {
    val node = parse(text, comments = true)
    assertEquals(print(node), text)
    assert(parse(print(node), comments = true).sameAs(node))
  }

  private def printsAs(text: String, expected: String)(implicit loc: munit.Location): Unit = {
    val node = parse(text, comments = true)
    assertEquals(print(node), expected)
    val again = parse(expected, comments = true)
    assertEquals(again, node)
    assertEquals(print(again), expected)
  }

  test("events of an explicit entry") {
    assertEquals(
      "? - a\n: b: c\n? d\n".events.map(_.toList),
      Right(
        List[EventKind](
          StreamStart,
          DocumentStart(),
          MappingStart(),
          SequenceStart(),
          Scalar("a"),
          SequenceEnd,
          MappingStart(),
          Scalar("b"),
          Scalar("c"),
          MappingEnd,
          Scalar("d"),
          Scalar(""),
          MappingEnd,
          DocumentEnd(),
          StreamEnd
        )
      )
    )
  }

  test("scalar keys, with and without a value, next to implicit ones") {
    assertEquals(
      parse("? a\n: b\nc: d\n? e\n? f\n"), {
        map(s("a") -> s("b"), s("c") -> s("d"), s("e") -> empty, s("f") -> empty)
      }
    )
    assertEquals(
      parse("a: 1\n? b\n&x c: 3\n"), {
        map(s("a") -> s("1"), s("b") -> empty, s("c") -> s("3"))
      }
    )
    assertEquals(parse("? a\n  b\n: c\n  d\n"), map(s("a b") -> s("c d")))
    assertEquals(parse("? |\n  a\n: >\n  b\n"), map(s("a\n") -> s("b\n")))
    assertEquals(parse("? 'a'\n: \"b\"\n"), map(s("a") -> s("b")))
    assertEquals(parse("?\n  a\n:\n  b\n"), map(s("a") -> s("b")))
    assertEquals(parse("? a\r\n: b\r\n"), map(s("a") -> s("b")))
  }

  test("collections as keys") {
    assertEquals(parse("? - a\n  - b\n: c\n"), map(seq(s("a"), s("b")) -> s("c")))
    assertEquals(
      parse("? a: 1\n  b: 2\n: c\n"), {
        map(map(s("a") -> s("1"), s("b") -> s("2")) -> s("c"))
      }
    )
    assertEquals(parse("?\n- a\n:\n- b\n"), map(seq(s("a")) -> seq(s("b"))))
    assertEquals(
      parse("? [a,\n   b]\n: {c: d}\n"), {
        map(seq(s("a"), s("b")) -> map(s("c") -> s("d")))
      }
    )
    assertEquals(parse("? ? a\n  : b\n: c\n"), map(map(s("a") -> s("b")) -> s("c")))
    assertEquals(parse("? ? a\n"), map(map(s("a") -> empty) -> empty))
    assertEquals(
      parse("x:\n  ? - a\n  : - b\ny: 1\n"), {
        map(s("x") -> map(seq(s("a")) -> seq(s("b"))), s("y") -> s("1"))
      }
    )
    assertEquals(
      parse("- ? a: b\n  : c: d\n- e\n"), {
        seq(map(map(s("a") -> s("b")) -> map(s("c") -> s("d"))), s("e"))
      }
    )
  }

  test("a collection key is found by content, and decodes") {
    val root = parse("? - a\n: 1\n? [b]\n: 2\n")
    root match {
      case MappingNode(m, _) => assertEquals(m.get(seq(s("b"))), Some(s("2")))
      case other             => fail(other.toString)
    }
    assertEquals(root.as[Map[List[String], Int]], Right(Map(List("a") -> 1, List("b") -> 2)))
  }

  test("collection keys are subject to duplicate detection by content") {
    rejected("? - a\n: 1\n? [a]\n: 2\n")
    rejected("? a: 1\n  b: 2\n: 1\n? {b: 2, a: 1}\n: 2\n")
    rejected("? a\n: 1\na: 2\n")
    assertEquals(
      parseYaml("? - a\n: 1\n? [a]\n: 2\n")(
        ParseSettings.default.withDuplicateKeys(DuplicateKeys.KeepLast)
      ),
      Right(map(seq(s("a")) -> s("2")))
    )
  }

  test("anchors, tags and aliases on explicit keys and values") {
    val node = parse("? &k !!str a\n: &v\n  - 1\n? *v\n: *k\n? &m\n  x: y\n: z\n")
    assertEquals(
      node, {
        map(
          s("a")                -> seq(s("1")),
          seq(s("1"))           -> s("a"),
          map(s("x") -> s("y")) -> s("z")
        )
      }
    )
  }

  test("what is not an explicit entry") {
    // `?` needs a blank after it
    assertEquals(parse("?a: b\n"), map(s("?a") -> s("b")))
    assertEquals(parse("a ? b: c\n"), map(s("a ? b") -> s("c")))
    assertEquals(parse("- a\n  ? b\n"), seq(s("a ? b")))
    // `?` and `:` only where an entry can start
    rejected("a: ? b\n")
    rejected("? a : ? b\n")
    rejected("--- ? a\n")
    rejected("a: b: c\n")
    // the `:` has the column of the `?`
    rejected("? a\n : b\n")
    rejected(" ? a\n: b\n")
    rejected("? - a\n- b\n: c\n")
  }

  test("a tab cannot indent a compact collection after `?` or `:`") {
    assertEquals(parse("?\ta\n:\tb\n"), map(s("a") -> s("b")))
    assertEquals(parse("?\t[a]\n:\t'b'\n"), map(seq(s("a")) -> s("b")))
    assertEquals(parse("?\t# c\n  - a\n"), map(seq(s("a")) -> empty))
    rejected("?\t-\n")
    rejected("?\tkey:\n")
    rejected("? \t? a\n")
    rejected("? a\n:\t- b\n")
    rejected("? a\n: \tb: c\n")
  }

  test("the depth limit counts nested keys") {
    assert(parseYaml("? " * 40 + "a").isRight)
    rejected("? " * 60 + "a")
  }

  test("the printer writes collection keys with `?`") {
    same("? - a\n  - b\n: c\n")
    same("? a: 1\n  b: 2\n: c\n")
    same("? - a\n: - b\n  - c\n")
    same("? - a\n: b: c\n  d: e\n")
    same("x:\n  ? - a\n  : b\n  y: z\n")
    same("- ? - a\n  : b\n- ? c: d\n  : e\n    f: g\n".replace("  : e\n    f: g\n", "  : f: g\n"))
    same("? - a\n:\n")
    same("? - a\n:\n- b\n") // both forms of indentation are kept
    same("? ? - a\n  : b\n: c\n")
    same("? &k\n  - a\n: &v !x\n  - b\nz: *k\n*v : 1\n")
    // a collection indented by one column cannot start on the line of the `?`
    same("?\n - a\n:\n - b\n")
    printsAs("?\n  - a\n:\n  - b\n", "? - a\n: - b\n")
    printsAs("? a\n: b\n? c\n", "a: b\nc:\n")
  }

  test("comments around explicit entries") {
    same("# before\n? - a # one\n  # two\n  - b\n# after\n: c # three\n".replace("# after\n", ""))
    same("x: 1\n\n# before\n? - a\n: b\n# end\n")
    same("? - a\n:\n  # of b\n  - b\n")
    same("- a\n# before\n- ? - a\n  : b\n")
    same("# c\n?\n- b:\n:\n")
    same("a:\n- b\n  # end of the sequence\n# about c\nc: 1\n")
    // a comment between the key and the value goes to the value
    val node = parse("? key\n# comment\n: value\n", comments = true)
    assertEquals(node, map(s("key") -> s("value")))
    assert(print(node).contains("# comment"), print(node))
    assertEquals(parse(print(node)), node)
    // the inline comments of a key and of its scalar value cannot share a line
    val two = parse("? key # one\n: value # two\n", comments = true)
    assertEquals(print(two), "key: # one\n  value # two\n".replace("key: # one", "key:  # one"))
    assertEquals(parse(print(two)), two)
  }

  test("a scalar key that is too long to be implicit is written with `?`") {
    val long = "k" * 1500
    val node = map(s(long) -> s("v"), s("a") -> s("b"), s(long + "x") -> seq(s("1")))
    assertEquals(print(node), s"? $long\n: v\na: b\n? ${long}x\n:\n  - 1\n")
    assertEquals(parse(print(node)), node)
    rejected(s"$long: v\n")
  }

  test("a collection key built in code prints as before") {
    val node = map(seq(s("a")) -> s("b"), map(s("c") -> s("d")) -> seq(s("e")))
    assertEquals(print(node), "?\n  - a\n: b\n?\n  c: d\n:\n  - e\n")
    assertEquals(parse(print(node)), node)
  }
}
