package org.virtuslab.yaml

import org.virtuslab.yaml.Node.{MappingNode, ScalarNode, SequenceNode}

/** Flow collections as keys, `? ` entries inside flow collections, single pairs, adjacent values. */
class FlowKeySuite extends BaseYamlSuite {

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

  test("flow collections as implicit keys in block context") {
    assertEquals(parse("[a, b]: c\n"), map(seq(s("a"), s("b")) -> s("c")))
    assertEquals(
      parse("{a: b}: c\nd: e\n"), {
        map(map(s("a") -> s("b")) -> s("c"), s("d") -> s("e"))
      }
    )
    assertEquals(parse("[]: a\n{}: b\n"), map(seq() -> s("a"), MappingNode() -> s("b")))
    assertEquals(
      parse("x:\n  [[a], {b: c}] : \n    - d\n"), {
        map(s("x") -> map(seq(seq(s("a")), map(s("b") -> s("c"))) -> seq(s("d"))))
      }
    )
    assertEquals(
      parse("- [a]: b\n  c: d\n- [e]\n"), {
        seq(map(seq(s("a")) -> s("b"), s("c") -> s("d")), seq(s("e")))
      }
    )
    assertEquals(parse("&x\n&y [a]: *y\n"), map(seq(s("a")) -> seq(s("a"))))
    assertEquals(parse("? []: x\n"), map(map(seq() -> s("x")) -> empty))
  }

  test("flow collections as keys in flow context") {
    assertEquals(
      parse("{a: [b, c], [d, e]: f}"), {
        map(s("a") -> seq(s("b"), s("c")), seq(s("d"), s("e")) -> s("f"))
      }
    )
    assertEquals(
      parse("{{a: b}: c, [d]}"),
      map(map(s("a") -> s("b")) -> s("c"), seq(s("d")) -> empty)
    )
    assertEquals(parse("{[a,\n  b]\n  : c}"), map(seq(s("a"), s("b")) -> s("c")))
    assertEquals(parse("[[a]: b, [c]]"), seq(map(seq(s("a")) -> s("b")), seq(s("c"))))
    assertEquals(
      parse("[[[[b,c]]: d, e]: 23]"), {
        seq(map(seq(map(seq(seq(s("b"), s("c"))) -> s("d")), s("e")) -> s("23")))
      }
    )
    assertEquals(
      parse("[&a [a, &b b], {*a : [c, *b], [d]: *b}]"), {
        val ab = seq(s("a"), s("b"))
        seq(ab, map(ab -> seq(s("c"), s("b")), seq(s("d")) -> s("b")))
      }
    )
  }

  test("explicit entries inside flow collections") {
    assertEquals(parse("[? foo\n bar : baz]"), seq(map(s("foo bar") -> s("baz"))))
    assertEquals(
      parse("[? a : b, ? c, ? [d] : e, f]"), {
        seq(map(s("a") -> s("b")), map(s("c") -> empty), map(seq(s("d")) -> s("e")), s("f"))
      }
    )
    assertEquals(
      parse("{? a : b, c: d, ? e, ? {f: g} : h}"), {
        map(s("a") -> s("b"), s("c") -> s("d"), s("e") -> empty, map(s("f") -> s("g")) -> s("h"))
      }
    )
    assertEquals(parse("{?\n  a : b, ? \"c\":d}"), map(s("a") -> s("b"), s("c") -> s("d")))
    assertEquals(parse("{? a, ? }"), map(s("a") -> empty, empty -> empty))
    // a pair inside a collection that is the explicit key is a pair of that collection
    assertEquals(parse("[? [a: b] : c]"), seq(map(seq(map(s("a") -> s("b"))) -> s("c"))))
  }

  test("a value next to a JSON-like key") {
    assertEquals(
      parse("[\"a\":b, 'c':d, {e: f}:g, [h]:i]"), {
        seq(
          map(s("a")                -> s("b")),
          map(s("c")                -> s("d")),
          map(map(s("e") -> s("f")) -> s("g")),
          map(seq(s("h"))           -> s("i"))
        )
      }
    )
    assertEquals(parse("{\"a\":1,[b]:[c]}"), map(s("a") -> s("1"), seq(s("b")) -> seq(s("c"))))
    // in block context the value needs a separation
    rejected("[a]:b\nc: d\n")
  }

  test("a question mark that is not an indicator") {
    assertEquals(parse("[?a, a?, a ? b]"), seq(s("?a"), s("a?"), s("a ? b")))
    assertEquals(parse("{?a: b}"), map(s("?a") -> s("b")))
  }

  test("invalid entries") {
    List(
      "[a, b\n]: c\n",         // an implicit key is on one line
      "x: 1\n[a,\n b]: c\n",   //
      "[[a,\n  b]: c]\n",      // in a flow sequence too
      "[\"a\"\n  : b]\n",      //
      "[a: b: c]",             //
      "{a: b: c}",             //
      "{a: b c: d}\n: x",      //
      "{? ? a}",               //
      "{? a : b : c}",         //
      "[\"a\" ? b]",           //
      "[?]",                   // `?` needs a blank after it
      "{?, a}",                //
      "{a: b, , c: d}",        //
      "{, a}",                 //
      "[a]: b: c\n",           //
      "a: [b]: c\n",           //
      "--- [a]: b\n",          //
      s"[${"a" * 1100}]: b\n", // at most 1024 characters
      s"[[${"a" * 1100}]: b]\n"
    ).foreach(rejected(_))
    // no such limits in a flow mapping
    assert(parseYaml(s"{[${"a" * 1100}]: b}").isRight)
  }

  test("deeply nested brackets are refused in linear time") {
    List("[" * 200000, "{" * 200000, "[a, " * 100000, "{? " * 100000).foreach(rejected(_))
  }

  test("collection keys in flow are subject to duplicate detection") {
    rejected("{[a]: 1, [a]: 2}")
    rejected("{[a]: 1, [b]: 2, ? [a] : 3}")
    rejected("{&a [b]: c, *a : d}") // an alias to an earlier key is a duplicate of it
  }

  test("a flow collection key is printed as it was written") {
    same("[a, b]: c\n{a: 1}: d\n[]: e\n")
    same("- [a]: b\n  c: [d]\n")
    same("a: {[b, c]: d, {e: f}: [g]}\n")
    same("&k [a, b]: c\nd: *k\n")
    same("!x [a]: b\n")
    same("? - [a]: b\n: c\n")
    assertEquals(print(parse("? [a,\n  b]\n: c\n")), "[a, b]: c\n")
  }

  test("an alias as a key inside a flow collection") {
    same("- &a x\n- {*a : 1}\n")
  }

  test("a long flow collection key is written with `?`") {
    val long = "k" * 1100
    val node = parse(s"? [$long]\n: v\n")
    assertEquals(print(node), s"? [$long]\n: v\n")
    assertEquals(parse(print(node)), node)
  }

  test("comments around flow collection keys") {
    same("# before\n[a, b]: c # after\n\n# next\n{d: e}: # inline\n  - f\n")
    val inside = parse("? [a, # one\n  b]\n: c\n", comments = true)
    assert(print(inside).contains("# one"), print(inside))
    assertEquals(parse(print(inside)), inside)
  }
}
