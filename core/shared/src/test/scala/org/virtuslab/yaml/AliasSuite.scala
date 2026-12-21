package org.virtuslab.yaml

import org.virtuslab.yaml.Node.{MappingNode, ScalarNode, SequenceNode}

/** The alias limit against "billion laughs", and the printer writing anchors and aliases (#14). */
class AliasSuite extends munit.FunSuite {

  private def parse(yaml: String): Node =
    parseYaml(yaml) match {
      case Right(n)  => n
      case Left(err) => fail(s"parse failed: ${err.msg}")
    }
  private def value(n: Node, key: String): Node = n match {
    case MappingNode(ms, _) =>
      ms.collectFirst { case (ScalarNode(k, _), v) if k == key => v }.getOrElse(fail(s"no $key"))
    case other => fail(other.toString)
  }

  /** The classic: each level refers to the one before nine times. */
  private def billionLaughs(levels: Int): String = {
    val lol = "a0: &a0 [" + List.fill(9)("\"lol\"").mkString(", ") + "]"
    val rest = (1 until levels).map { i =>
      s"a$i: &a$i [" + List.fill(9)(s"*a${i - 1}").mkString(", ") + "]"
    }
    (lol +: rest).mkString("\n")
  }

  // --- the limit ---

  test("a billion-laughs document is a Left, not a hang or an out-of-memory") {
    val r = parseYaml(billionLaughs(10))
    assert(r.isLeft, "accepted")
    assert(r.left.toOption.get.msg.contains("aliases to collections"), r.left.toOption.get.msg)
    assert(parseManyYamls(billionLaughs(10)).isLeft)
    assert(billionLaughs(10).as[Map[String, List[String]]].isLeft)
  }

  test("the default limit is 50 aliases to collections: 50 pass, 51 fail") {
    def doc(n: Int): String =
      "base: &b [1, 2]\n" + (1 to n).map(i => s"k$i: *b").mkString("\n")
    assertEquals(ParseSettings.default.maxAliasesForCollections, 50)
    assert(parseYaml(doc(50)).isRight)
    val over = parseYaml(doc(51))
    assert(over.isLeft)
    assert(over.left.toOption.get.msg.contains("more than 50"), over.left.toOption.get.msg)
    // mappings count too
    val maps = "base: &m {a: 1}\n" + (1 to 51).map(i => s"k$i: *m").mkString("\n")
    assert(parseYaml(maps).isLeft)
  }

  test("aliases to scalars are not counted") {
    val doc = "s: &s plain\n" + (1 to 500).map(i => s"k$i: *s").mkString("\n")
    assert(parseYaml(doc).isRight)
  }

  test("the limit is per document") {
    def doc(n: Int): String = "base: &b [1]\n" + (1 to n).map(i => s"k$i: *b").mkString("\n")
    val two                 = doc(40) + "\n---\n" + doc(40) + "\n"
    assert(parseManyYamls(two).isRight)
    assert(parseManyYamls(doc(40) + "\n---\n" + doc(60)).isLeft)
  }

  test("the limit is a setting") {
    val doc = "base: &b [1]\n" + (1 to 10).map(i => s"k$i: *b").mkString("\n")
    val low = ParseSettings.default.withMaxAliasesForCollections(9)
    assert(parseYaml(doc)(low).isLeft)
    assert(parseYaml(doc)(ParseSettings.default.withMaxAliasesForCollections(10)).isRight)
    assert(parseYaml(doc)(ParseSettings.default.withMaxAliasesForCollections(0)).isLeft)
    assert(
      parseYaml("a: &s x\nb: *s")(ParseSettings.default.withMaxAliasesForCollections(0)).isRight
    )
    intercept[IllegalArgumentException](ParseSettings.default.withMaxAliasesForCollections(-1))
    assertEquals(low.maxAliasesForCollections, 9)
    assertNotEquals(low, ParseSettings.default)
    assert("a: 1".as[Map[String, Int]](implicitly, LoadSettings.empty, low).isRight)
    assert(
      billionLaughs(10).as[Map[String, List[String]]](implicitly, LoadSettings.empty, low).isLeft
    )
  }

  test("a higher limit accepts the document, and the shared structure stays small") {
    val high = ParseSettings.default.withMaxAliasesForCollections(1000)
    val node = parseYaml(billionLaughs(10))(high).toOption.get
    // every level is one object, referred to nine times
    val a9 = value(node, "a9")
    a9 match {
      case SequenceNode(ns, _) => assert(ns.forall(_ eq value(node, "a8")))
      case other               => fail(other.toString)
    }
  }

  // --- printing ---

  test("print keeps &a / *a instead of duplicating content") {
    val node = parse("a: &x [1, 2]\nb: *x\nc: *x\n")
    val out  = node.asYaml
    assertEquals(out.split("&x").length - 1, 1, out)
    assertEquals(out.split("\\*x").length - 1, 2, out)
    assertEquals(
      out.linesIterator.count(_.contains("[1, 2]")),
      1,
      out
    ) // the content is written once
    val again = parse(out)
    assertEquals(again, node)
    assert(value(again, "b") eq value(again, "a"))
    assert(value(again, "c") eq value(again, "a"))
  }

  test("print: anchors on scalars, mappings, sequences and empty collections round-trip") {
    for (
      src <- List(
        "k: &s v\nm: *s\nn: *s\n",
        "base: &d\n  x: 1\n  y: 2\nuse: *d\n",
        "- &a\n  - 1\n  - 2\n- *a\n- &m\n  k: v\n- *m\n",
        "- &e []\n- *e\n- &f {}\n- *f\n",
        "x: &a\n  k: 1\ny:\n  - *a\n  - z: *a\n",
        "&top\nk: v\n"
      )
    ) {
      val node  = parse(src)
      val again = parse(node.asYaml)
      assertEquals(again, node, node.asYaml)
      assert(again.sameAs(node), s"${node.asYaml}")
    }
  }

  test("print writes an anchor on the first occurrence and an alias for every later one") {
    val out = parse("a: &v [x]\nb: *v\nc: *v\nd: *v\n").asYaml
    assertEquals(out, "a: &v [x]\nb: *v\nc: *v\nd: *v\n")
    val scalars = parse("a: &s one\nb: *s\n").asYaml
    assertEquals(scalars, "a: &s one\nb: *s\n")
    val nested = parse("- &a\n  - 1\n- *a\n").asYaml
    assertEquals(nested, "- &a\n  - 1\n- *a\n")
  }

  test("print: a node with an anchor that is used once keeps its anchor") {
    assertEquals(parse("a: &only [x]\nb: y\n").asYaml, "a: &only [x]\nb: y\n")
  }

  test("print: a shared node without an anchor name is written in full, as before") {
    val shared = SequenceNode(ScalarNode("x"))
    val node = MappingNode(
      (ScalarNode("a"): Node) -> (shared: Node),
      (ScalarNode("b"): Node) -> (shared: Node)
    )
    val out = node.asYaml
    assert(!out.contains("&") && !out.contains("*"), out)
    assertEquals(out.linesIterator.count(_.trim == "- x"), 2, out)
  }

  test("print: the same anchor name on two different objects is written as an anchor twice") {
    val first  = parse("&n [1]")
    val second = parse("&n [2]")
    val node   = SequenceNode(first, second)
    val out    = node.asYaml
    assertEquals(out.split("&n").length - 1, 2, out)
    assert(!out.contains("*n"), out)
  }

  test("print: an alias used as a mapping key") {
    val node  = parse("&k key: 1\nother: *k\n")
    val again = parse(node.asYaml)
    assertEquals(again, node)
  }

  test("print of a document without anchors is unchanged") {
    assertEquals(parse("a: 1\nb:\n  - x\n  - y\n").asYaml, "a: 1\nb:\n  - x\n  - y\n")
  }

  test("parse, print and parse: aliases survive a document that uses them heavily") {
    val src =
      "defaults: &d\n  a: 1\n  b: [x, y]\nlist:\n" +
        (1 to 30).map(i => s"  - name: n$i\n    cfg: *d").mkString("\n") + "\n"
    val node = parse(src)
    val out  = node.asYaml
    assertEquals(out.split("&d").length - 1, 1)
    assertEquals(out.split("\\*d").length - 1, 30)
    assertEquals(parse(out), node)
  }
}
