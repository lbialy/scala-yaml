package org.virtuslab.yaml

/** The tag of a collection, the non-specific tag, and decoding of tagged collections. */
class CollectionTagSuite extends munit.FunSuite {

  private def parse(text: String): Node =
    parseYaml(text).fold(e => fail(s"parse failed: ${e.msg}\n$text"), identity)

  private def ok[T](result: Either[YamlError, T]): T =
    result.fold(e => fail(e.msg), identity)

  private def value(root: Node, key: String): Node = root match {
    case Node.MappingNode(m, _) => m(Node.ScalarNode(key))
    case other                  => fail(s"not a mapping: $other")
  }

  private val yaml = "tag:yaml.org,2002:"

  test("a collection keeps the tag it was written with") {
    assertEquals(parse("!!set {a, b}").tag, CustomTag(s"${yaml}set"): Tag)
    assertEquals(parse("!foo [1]").tag, CustomTag("!foo"): Tag)
    assertEquals(parse("--- !!omap\n- a: 1\n").tag, CustomTag(s"${yaml}omap"): Tag)
    val root = parse("a: !seq\n  - 1\nb: !<tag:e.com,2000:m>\n  c: d\ne: !x\n- 1\n")
    assertEquals(value(root, "a").tag, CustomTag("!seq"): Tag)
    assertEquals(value(root, "b").tag, CustomTag("tag:e.com,2000:m"): Tag)
    assertEquals(value(root, "e").tag, CustomTag("!x"): Tag)
  }

  test("an untagged collection, or one tagged !!map or !!seq, has the tag of its kind") {
    assertEquals(parse("{a: 1}").tag, Tag.map)
    assertEquals(parse("- 1").tag, Tag.seq)
    assertEquals(parse("!!map {a: 1}"), parse("{a: 1}"))
    assertEquals(parse("!!seq [1]"), parse("[1]"))
  }

  test("the non-specific tag gives str, seq and map by the kind of the node") {
    assertEquals(parse("! 12"), new Node.ScalarNode("12", Tag.str): Node)
    assertEquals(parse("! null").tag, Tag.str)
    assertEquals(parse("! true").tag, Tag.str)
    assertEquals(parse("!"), new Node.ScalarNode("", Tag.str): Node)
    assertEquals(parse("! '12'").tag, Tag.str)
    assertEquals(parse("! [1]"), parse("[1]"))
    assertEquals(parse("! {a: 1}"), parse("{a: 1}"))
    assertEquals(parse("a: !\n  b: 1\n"), parse("a:\n  b: 1\n"))
    assertEquals(ok(decodeYaml[Any]("[! 12, 12]")), List("12", 12): Any)
  }

  test("equality of collections includes the tag") {
    assertNotEquals(parse("!foo [1]"), parse("[1]"))
    assertNotEquals(parse("!!set {a}"), parse("{a}"))
  }

  test("a tagged collection decodes into Any by its shape") {
    assertEquals(
      ok(decodeYaml[Any]("!!set {a, b}")),
      Map[Any, Any]("a" -> None, "b" -> None): Any
    )
    assertEquals(ok(decodeYaml[Any]("!custom {a: 1}")), Map[Any, Any]("a" -> 1): Any)
    assertEquals(
      ok(decodeYaml[Any]("a: !custom [1, !x [2]]")), {
        Map[Any, Any]("a" -> List(1, List(2))): Any
      }
    )
    // a scalar has no shape to fall back on
    assert(decodeYaml[Any]("!custom 1").isLeft)
  }

  test("a tagged collection decodes into the usual types") {
    assertEquals(ok(decodeYaml[Map[String, Int]]("!custom {a: 1}")), Map("a" -> 1))
    assertEquals(
      ok(decodeYaml[Map[String, Option[Int]]]("!!set {a, b}")),
      Map[String, Option[Int]]("a" -> None, "b" -> None)
    )
    assertEquals(ok(decodeYaml[List[Int]]("!custom [1, 2]")), List(1, 2))
    assertEquals(ok(decodeYaml[Seq[Map[String, Int]]]("!!omap\n- a: 1\n")), Seq(Map("a" -> 1)))
  }

  test("a constructor registered for the tag of a collection is used") {
    val keys = YamlDecoder.from[Set[String]] { case Node.MappingNode(m, _) =>
      Right(m.keysIterator.collect { case Node.ScalarNode(v, _) => v }.toSet)
    }
    val sum = YamlDecoder.from[Int] { case Node.SequenceNode(ns, _) =>
      Right(ns.collect { case Node.ScalarNode(v, _) => v.toInt }.sum)
    }
    implicit val settings: LoadSettings =
      LoadSettings(Map(CustomTag(s"${yaml}set") -> keys, CustomTag("!sum") -> sum))
    assertEquals(
      ok(decodeYaml[Any]("a: !!set {x, y}\nb: !sum [1, 2]\nc: !other [1]\n")),
      Map[Any, Any]("a" -> Set("x", "y"), "b" -> 3, "c" -> List(1)): Any
    )
  }

  test("the printer writes the tag of a collection back") {
    def same(text: String)(implicit loc: munit.Location): Unit = {
      val printed = parse(text).asYaml.replace(System.lineSeparator(), "\n")
      assertEquals(printed, text)
      assert(parse(printed).sameAs(parse(text)))
    }
    same("!!set {a: , b: }\n".replace(": ,", ":,").replace(": }", ":}"))
    same("a: !seq\n  - 1\nb: !foo [1, !bar {x: 1}]\nc: &d !!map\n  x: y\ne: !x []\n")
    same("- !!seq\n  - 1\n- !!map {}\n")
    // `!` has no form of its own in a node: it is written as the tag it stands for
    assertEquals(parse("! 12").asYaml.trim, "!!str 12")
    assertEquals(parse("! [1]").asYaml.trim, "!!seq [1]")
    // built in code, without a presentation
    assertEquals(
      Node.SequenceNode(Seq(Node.ScalarNode("1")), CustomTag("!x")).asYaml.replace("\r", ""),
      "!x\n- 1\n"
    )
  }
}
