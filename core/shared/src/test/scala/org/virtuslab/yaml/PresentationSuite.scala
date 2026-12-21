package org.virtuslab.yaml

import org.virtuslab.yaml.Node.{MappingNode, ScalarNode, SequenceNode}

/** Presentation, content-only equality and sameAs (#12). */
class PresentationSuite extends munit.FunSuite {

  private def parse(yaml: String): Node =
    parseYaml(yaml) match {
      case Right(n)  => n
      case Left(err) => fail(s"parse failed: ${err.msg}")
    }

  private def mapping(n: Node): Map[Node, Node] = n match {
    case MappingNode(ms, _) => ms
    case other              => fail(s"not a mapping: $other")
  }
  private def seq(n: Node): Seq[Node] = n match {
    case SequenceNode(ns, _) => ns
    case other               => fail(s"not a sequence: $other")
  }
  private def valueOf(n: Node, key: String): Node =
    mapping(n)
      .collectFirst { case (ScalarNode(k, _), v) if k == key => v }
      .getOrElse(fail(s"no $key"))
  private def style(n: Node): Option[ScalarStyle] = n.presentation.scalarStyle

  // --- equality ---

  test("a node built in code equals a parsed a, 'a' and \"a\"") {
    val built = ScalarNode("a")
    for (src <- List("a", "'a'", "\"a\"")) assertEquals(parse(src), built, src)
    for (src <- List("a", "'a'", "\"a\"")) assertEquals(built, parse(src), src)
    assertEquals(built.hashCode, parse("'a'").hashCode)
  }

  test("a node built in code finds a parsed key with Map.get") {
    val ms = mapping(parse("a: 1\nb: 2\n'c': 3\n\"d\": 4"))
    assertEquals(ms.get(ScalarNode("a")).map(_.asInstanceOf[ScalarNode].value), Some("1"))
    assertEquals(ms.get(ScalarNode("c")).map(_.asInstanceOf[ScalarNode].value), Some("3"))
    assertEquals(ms.get(ScalarNode("d")).map(_.asInstanceOf[ScalarNode].value), Some("4"))
    assertEquals(ms.get(ScalarNode("zzz")), None)
    assert(ms.contains(ScalarNode("b")))
  }

  test("a large parsed mapping is found by built keys too (indexed lookup)") {
    val yaml = (1 to 50).map(i => s"key$i: v$i").mkString("\n")
    val ms   = mapping(parse(yaml))
    for (i <- List(1, 17, 50)) {
      assertEquals(ms.get(ScalarNode(s"key$i")).map(_.asInstanceOf[ScalarNode].value), Some(s"v$i"))
    }
  }

  test("equality ignores positions and presentation, and compares content") {
    assertEquals(parse("[a, b]"), parse("- a\n- b"))
    assertEquals(parse("{a: 1, b: 2}"), parse("a: 1\nb: 2"))
    assertEquals(parse("{a: 1, b: 2}"), parse("b: 2\na: 1")) // a mapping is unordered
    assertNotEquals(parse("[a, b]"), parse("[b, a]"))
    assertNotEquals(parse("a"), parse("b"))
    assertNotEquals(parse("1"), parse("\"1\"")) // different tags: an int and a string
    assertEquals(parse("a: [1, {b: c}]"), parse("a:\n  - 1\n  - b: c"))
    assertEquals(parse("a: [1, {b: c}]").hashCode, parse("a:\n  - 1\n  - b: c").hashCode)
  }

  test("nodes built in code compare with parsed ones") {
    assertEquals(parse("[a, b]"), SequenceNode(ScalarNode("a"), ScalarNode("b")))
    assertEquals(
      parse("a: b"),
      MappingNode((ScalarNode("a"): Node) -> (ScalarNode("b"): Node))
    )
  }

  test("duplicate keys: every key is kept and a lookup finds the last, small or large") {
    for (n <- List(2, 20)) {
      val filler = (1 to n).map(i => s"f$i: x").mkString("\n")
      val ms     = mapping(parse(s"a: 1\n$filler\na: 2"))
      assertEquals(ms.size, n + 2)
      assertEquals(ms.get(ScalarNode("a")).map(_.asInstanceOf[ScalarNode].value), Some("2"))
    }
  }

  // --- presentation of scalars ---

  test("nodes built in code have an empty presentation") {
    assertEquals(ScalarNode("a").presentation, Presentation.empty)
    assert(SequenceNode(ScalarNode("a")).presentation.isEmpty)
    assert(MappingNode((ScalarNode("a"): Node) -> (ScalarNode("b"): Node)).presentation.isEmpty)
  }

  test("scalar styles are recorded") {
    val root = parse("a: plain\nb: 'single'\nc: \"double\"\nd: |\n  lit\ne: >\n  fold\n")
    assertEquals(style(valueOf(root, "a")), Some(ScalarStyle.Plain))
    assertEquals(style(valueOf(root, "b")), Some(ScalarStyle.SingleQuoted))
    assertEquals(style(valueOf(root, "c")), Some(ScalarStyle.DoubleQuoted))
    assertEquals(style(valueOf(root, "d")), Some(ScalarStyle.Literal))
    assertEquals(style(valueOf(root, "e")), Some(ScalarStyle.Folded))
  }

  test("block scalar chomping and indentation indicators are recorded") {
    val root = parse(
      "a: |-\n  x\nb: |+\n  x\n\nc: >2\n    x\nd: |1-\n  x\ne: >+1\n  x\nf: |\n  x\n"
    )
    def block(k: String) = style(valueOf(root, k)).get.asInstanceOf[ScalarStyle.Block]
    assertEquals(block("a").chomping, Chomping.Strip)
    assertEquals(block("a").indentation, 0)
    assertEquals(block("b").chomping, Chomping.Keep)
    assertEquals(block("c").folded, true)
    assertEquals(block("c").indentation, 2)
    assertEquals(block("d").chomping, Chomping.Strip)
    assertEquals(block("d").indentation, 1)
    assertEquals(block("e").chomping, Chomping.Keep)
    assertEquals(block("e").indentation, 1)
    assertEquals(block("f").chomping, Chomping.Clip)
    assertEquals(block("f").literal, true)
    assert(block("f") eq ScalarStyle.Literal)
  }

  test("scalar presentations are shared, not allocated per node") {
    val ns = seq(parse("[a, b, 'c', 'd', \"e\"]"))
    assert(ns(0).presentation eq ns(1).presentation)
    assert(ns(2).presentation eq ns(3).presentation)
    assert(!(ns(0).presentation eq ns(2).presentation))
    val bs = seq(parse("- |-\n  x\n- |-\n  y\n"))
    assert(bs(0).presentation eq bs(1).presentation)
    assert(
      ScalarStyle.Block(folded = true, Chomping.Keep, 3) eq ScalarStyle.Block(
        true,
        Chomping.Keep,
        3
      )
    )
  }

  // --- presentation of collections ---

  test("flow versus block collections") {
    val root = parse("a: [1, 2]\nb: {c: d}\ne:\n  - 1\nf:\n  g: h\n")
    assert(valueOf(root, "a").presentation.flow)
    assert(valueOf(root, "b").presentation.flow)
    assert(!valueOf(root, "e").presentation.flow)
    assert(!valueOf(root, "f").presentation.flow)
    assert(!root.presentation.flow)
    assert(parse("[a]").presentation.flow)
    assert(!parse("- a").presentation.flow)
  }

  test("a block sequence under a key is indentless or indented, per node") {
    val root = parse("indented:\n  - a\n  - b\nflush:\n- c\n- d\nfour:\n    - e\n")
    assertEquals(valueOf(root, "indented").presentation.indentation, Some(2))
    assertEquals(valueOf(root, "flush").presentation.indentation, Some(0))
    assertEquals(valueOf(root, "four").presentation.indentation, Some(4))
    assertEquals(root.presentation.indentation, Some(0))
  }

  test("the indentation of nested block collections is relative to the parent") {
    val root = parse("a:\n   b:\n      c: 1\n   d:\n     - x\n")
    val a    = valueOf(root, "a")
    assertEquals(a.presentation.indentation, Some(3))
    assertEquals(valueOf(a, "b").presentation.indentation, Some(3))
    assertEquals(valueOf(a, "d").presentation.indentation, Some(2))
    val s = parse("- - a\n  - b\n-   c: 1\n    d: 2\n")
    assertEquals(seq(s)(0).presentation.indentation, Some(2))
    assertEquals(seq(s)(1).presentation.indentation, Some(4))
  }

  // --- anchors, tags, document markers ---

  test("anchor names are kept, an alias is the anchored node itself") {
    val root = parse("a: &x [1, 2]\nb: *x\nc: &s plain\nd: *s\n")
    val a    = valueOf(root, "a")
    assertEquals(a.presentation.anchor, Some("x"))
    assert(valueOf(root, "b") eq a)
    assertEquals(valueOf(root, "c").presentation.anchor, Some("s"))
    assert(valueOf(root, "d") eq valueOf(root, "c"))
  }

  test("an explicitly written tag is recorded, a resolved one is not") {
    val root = parse("a: !!str 1\nb: \"1\"\nc: 1\nd: !!seq [x]\ne: !custom v\n")
    assert(valueOf(root, "a").presentation.explicitTag)
    assert(!valueOf(root, "b").presentation.explicitTag)
    assert(!valueOf(root, "c").presentation.explicitTag)
    assert(valueOf(root, "d").presentation.explicitTag)
    assert(valueOf(root, "e").presentation.explicitTag)
  }

  test("document markers are recorded on the root node") {
    assertEquals(parse("a").presentation.explicitDocumentStart, false)
    assertEquals(parse("---\na\n").presentation.explicitDocumentStart, true)
    assertEquals(parse("---\na\n").presentation.explicitDocumentEnd, false)
    assertEquals(parse("a\n...\n").presentation.explicitDocumentEnd, true)
    val both = parse("---\n[a]\n...\n").presentation
    assert(both.explicitDocumentStart && both.explicitDocumentEnd)
    val docs = parseManyYamls("---\na\n---\nb\n...\n").toOption.get
    assertEquals(docs.map(_.presentation.explicitDocumentStart), List(true, true))
    assertEquals(docs.map(_.presentation.explicitDocumentEnd), List(false, true))
    assert(!seq(parse("---\n- a\n"))(0).presentation.explicitDocumentStart)
  }

  // --- sameAs ---

  test("sameAs tells styles apart where equals does not") {
    assertEquals(parse("a"), parse("'a'"))
    assert(!parse("a").sameAs(parse("'a'")))
    assert(!parse("'a'").sameAs(parse("\"a\"")))
    assert(parse("'a'").sameAs(parse("'a'")))
    assert(!parse("[a]").sameAs(parse("- a")))
    assert(!parse("{a: b}").sameAs(parse("a: b")))
    assert(!parse("k:\n  - a").sameAs(parse("k:\n- a")))
    assert(!parse("a: |\n  x").sameAs(parse("a: |-\n  x")))
    assert(!parse("a: &n x").sameAs(parse("a: x")))
    assert(!parse("a: !!str x").sameAs(parse("a: x")))
  }

  test("sameAs ignores positions and compares children and order") {
    assert(parse("a: 1\nb: [x, y]").sameAs(parse("a:    1\n\n\nb: [x,    y]")))
    assert(parse("- a\n- b").sameAs(parse("- a\n- b")))
    assert(!parse("- a\n- b").sameAs(parse("- a\n- c")))
    assert(!parse("- a").sameAs(parse("- a\n- b")))
    assert(!parse("a: 1\nb: 2").sameAs(parse("b: 2\na: 1"))) // the order of keys is presentation
    assertEquals(parse("a: 1\nb: 2"), parse("b: 2\na: 1"))
    assert(!ScalarNode("a").sameAs(parse("a"))) // built nodes have no presentation
    assert(ScalarNode("a").sameAs(ScalarNode("a")))
    assert(!parse("a").sameAs(parse("[a]")))
  }

  test("Presentation values: equality, hashCode, toString") {
    val p = Presentation.empty.withFlow(true).withAnchor("x")
    assertEquals(p, Presentation.empty.withFlow(true).withAnchor("x"))
    assertEquals(p.hashCode, Presentation.empty.withFlow(true).withAnchor("x").hashCode)
    assertNotEquals(p, Presentation.empty)
    assertEquals(Presentation.empty.toString, "Presentation.empty")
    assert(p.toString.contains("flow") && p.toString.contains("anchor = x"))
    assertEquals(
      ScalarStyle.Block(folded = false, Chomping.Strip, 2).toString,
      "Block(|-2)"
    )
    intercept[IllegalArgumentException](ScalarStyle.Block(folded = false, Chomping.Clip, 10))
  }
}
