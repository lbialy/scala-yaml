package org.virtuslab.yaml

import org.virtuslab.yaml.Node.{MappingNode, ScalarNode, SequenceNode}

/**
 * The merge key `<<` (https://yaml.org/type/merge.html), with the decisions of PARSER.md, "Merge
 * keys". yaml-test-suite does not cover it.
 */
class MergeKeySuite extends munit.FunSuite {

  private val off = ParseSettings.default.withMergeKeys(false)

  private def parse(text: String, settings: ParseSettings = ParseSettings.default): Node =
    parseYaml(text)(settings).fold(e => fail(s"parse failed: ${e.msg}\n$text"), identity)

  private def print(node: Node): String = node.asYaml.replace(System.lineSeparator(), "\n")

  private def s(value: String): Node = ScalarNode(value)

  private def value(root: Node, key: String): Node = root match {
    case MappingNode(m, _) => m.getOrElse(s(key), fail(s"no key $key in $m"))
    case other             => fail(s"not a mapping: $other")
  }

  /** The entries of the mapping under `key`, in order; every value is a scalar. */
  private def entries(text: String, key: String): List[(String, String)] =
    value(parse(text), key) match {
      case MappingNode(m, _) =>
        m.toList.map {
          case (ScalarNode(k, _), ScalarNode(v, _)) => k -> v
          case other                                => fail(other.toString)
        }
      case other => fail(other.toString)
    }

  private def error(text: String, settings: ParseSettings = ParseSettings.default)(implicit
      loc: munit.Location
  ): String =
    parseYaml(text)(settings).fold(_.msg, n => fail(s"accepted: $n"))

  test("the example of the merge type") {
    val anchors = """|- &CENTER { x: 1, y: 2 }
                     |- &LEFT { x: 0, y: 2 }
                     |- &BIG { r: 10 }
                     |- &SMALL { r: 1 }
                     |""".stripMargin
    val expected = Map("x" -> "1", "y" -> "2", "r" -> "10", "label" -> "center/big")
    List(
      "- x: 1\n  y: 2\n  r: 10\n  label: center/big\n",
      "- << : *CENTER\n  r: 10\n  label: center/big\n",
      "- << : [ *CENTER, *BIG ]\n  label: center/big\n",
      "- << : [ *BIG, *LEFT, *SMALL ]\n  x: 1\n  label: center/big\n"
    ).foreach { entry =>
      parse(anchors + entry) match {
        case SequenceNode(nodes, _) =>
          assertEquals(nodes.last.as[Map[String, String]], Right(expected), entry)
        case other => fail(other.toString)
      }
    }
  }

  test("a single alias: merged entries first, then the mapping's own") {
    assertEquals(
      entries("d: &d {a: 1, b: 2}\nm:\n  x: 0\n  <<: *d\n  y: 9\n", "m"),
      List("a" -> "1", "b" -> "2", "x" -> "0", "y" -> "9")
    )
  }

  test("a key of the mapping itself wins, before and after the merge key") {
    val expected = List("b" -> "2", "a" -> "mine")
    assertEquals(entries("d: &d {a: 1, b: 2}\nm:\n  a: mine\n  <<: *d\n", "m"), expected)
    assertEquals(entries("d: &d {a: 1, b: 2}\nm:\n  <<: *d\n  a: mine\n", "m"), expected)
    // compared by content: `"a"` overrides `a`
    assertEquals(entries("d: &d {a: 1, b: 2}\nm: {<<: *d, \"a\": mine}\n", "m"), expected)
  }

  test("in a sequence the earlier mapping wins") {
    assertEquals(
      entries("p: &p {a: 1, b: 1}\nq: &q {b: 2, c: 2}\nm:\n  <<: [*p, *q]\n  z: 0\n", "m"),
      List("a" -> "1", "b" -> "1", "c" -> "2", "z" -> "0")
    )
    assertEquals(
      entries("p: &p {a: 1, b: 1}\nq: &q {b: 2, c: 2}\nm:\n  <<:\n  - *q\n  - *p\n", "m"),
      List("b" -> "2", "c" -> "2", "a" -> "1")
    )
    assertEquals(entries("m: {<<: [], a: 1}", "m"), List("a" -> "1"))
  }

  test("inline mappings, alone and in a sequence") {
    assertEquals(
      entries("m:\n  <<: {a: 1, b: 2}\n  b: 3\n", "m"),
      List("a" -> "1", "b" -> "3")
    )
    assertEquals(entries("m:\n  <<:\n    a: 1\n  b: 3\n", "m"), List("a" -> "1", "b" -> "3"))
    assertEquals(
      entries("d: &d {a: 1}\nm:\n  <<: [{a: 0, c: 5}, *d]\n", "m"),
      List("a" -> "0", "c" -> "5")
    )
  }

  test("a merged mapping that itself merges") {
    val text = """|base: &base {a: 1, b: 1, c: 1}
                  |mid: &mid
                  |  <<: *base
                  |  b: 2
                  |  d: 2
                  |top:
                  |  <<: *mid
                  |  c: 3
                  |""".stripMargin
    assertEquals(entries(text, "mid"), List("a" -> "1", "c" -> "1", "b" -> "2", "d" -> "2"))
    assertEquals(entries(text, "top"), List("a" -> "1", "b" -> "2", "d" -> "2", "c" -> "3"))
    assertEquals(
      entries("m: {<<: {<<: {a: 1}, b: 2}, c: 3}", "m"), {
        List("a" -> "1", "b" -> "2", "c" -> "3")
      }
    )
  }

  test("merging does not change the merged mapping, and copies nothing below it") {
    val root = parse("d: &d {deep: {x: 1}}\nm:\n  <<: *d\n  y: 2\n")
    assertEquals(value(root, "d"), parse("{deep: {x: 1}}"))
    assert(value(value(root, "m"), "deep") eq value(value(root, "d"), "deep"))
  }

  test("large mappings") {
    val d    = (1 to 100).map(i => s"  k$i: d").mkString("\n")
    val m    = (50 to 150).map(i => s"  k$i: m").mkString("\n")
    val got  = entries(s"d: &d\n$d\nm:\n  <<: *d\n$m\n", "m")
    val want = (1 to 49).map(i => s"k$i" -> "d") ++ (50 to 150).map(i => s"k$i" -> "m")
    assertEquals(got, want.toList)
  }

  test("what is a merge key") {
    assertEquals(entries("m: {!!merge <<: {a: 1}}", "m"), List("a" -> "1"))
    assertEquals(entries("m: {!!merge \"<<\": {a: 1}}", "m"), List("a" -> "1"))
    assertEquals(entries("m: {? << : {a: 1}}", "m"), List("a" -> "1"))
    // ordinary keys
    List("\"<<\": 1", "'<<': 1", "!!str <<: 1", "! <<: 1", "!x <<: 1", "<<<: 1", "<: 1").foreach {
      t => assertEquals(parse(t).as[Map[String, Int]].map(_.values.toList), Right(List(1)), t)
    }
    // `<<` is special as a key only
    assertEquals(parse("a: <<\n").as[Map[String, String]], Right(Map("a" -> "<<")))
    assertEquals(parse("- <<\n").as[List[String]], Right(List("<<")))
    // an ordinary "<<" next to a merge key is not a duplicate of it
    assertEquals(entries("m: {<<: {a: 1}, \"<<\": 2}", "m"), List("a" -> "1", "<<" -> "2"))
  }

  test("invalid values are errors") {
    List(
      "<<: 1",
      "<<:",
      "<<: [1, 2]",
      "<<: [{a: 1}, 2]",
      "<<: [[{a: 1}]]",
      "a: &a text\nb:\n  <<: *a\n",
      "a: &a [1]\nb:\n  <<: *a\n"
    ).foreach { t =>
      val msg = error(t)
      assert(msg.contains("merge key must be a mapping"), msg)
    }
    assert(error("x: 1\n<<: 1\n").contains("line 1, column 0"))
  }

  test("two merge keys in a mapping are duplicates") {
    val text = "p: &p {a: 1}\nq: &q {b: 2}\nm:\n  <<: *p\n  <<: *q\n"
    assert(error(text).contains("Duplicate key '<<'"))
    val last = parse(text, ParseSettings.default.withDuplicateKeys(DuplicateKeys.KeepLast))
    assertEquals(value(last, "m"), parse("{b: 2}"))
    // the ordinary keys are still checked
    assert(error("m: {<<: {a: 1}, b: 1, b: 2}").contains("Duplicate key 'b'"))
  }

  test("with merge keys off, << is an ordinary string key") {
    val node = parse("d: &d {a: 1}\nm:\n  <<: *d\n  b: 2\n", off)
    assertEquals(value(node, "m"), MappingNode(s("<<") -> parse("{a: 1}"), s("b") -> s("2")): Node)
    assertEquals(parse("<<: 1", off).as[Map[String, Int]], Right(Map("<<" -> 1)))
    assert(error("{<<: 1, <<: 2}", off).contains("Duplicate key"))
  }

  test("merging counts against the alias limit") {
    def doc(n: Int): String =
      "d: &d {a: 1}\n" + (1 to n).map(i => s"m$i:\n  <<: *d\n").mkString
    assert(parseYaml(doc(50)).isRight)
    assert(error(doc(51)).contains("more than 50 aliases"))
    val in = "d: &d {a: 1}\nm:\n  <<: [" + List.fill(51)("*d").mkString(", ") + "]\n"
    assert(error(in).contains("more than 50 aliases"))
    assert(parseYaml(doc(60))(ParseSettings.default.withMaxAliasesForCollections(60)).isRight)
  }

  test("a chain of merges does not explode") {
    val chain = (1 to 40).map(i => s"m$i: &m$i\n  <<: *m${i - 1}\n  k$i: $i\n").mkString
    assertEquals(entries("m0: &m0 {k0: 0}\n" + chain, "m40").size, 41)
  }

  test("the printer writes the merged mapping") {
    assertEquals(
      print(parse("d: &d\n  a: 1\n  b: [x]\nm:\n  <<: *d\n  c: 2\n")),
      "d: &d\n  a: 1\n  b: [x]\nm:\n  a: 1\n  b: [x]\n  c: 2\n"
    )
    // a merged value with an anchor is the same object, so it is written as an alias
    assertEquals(
      print(parse("d: &d\n  a: &a [x]\nm:\n  <<: *d\n")),
      "d: &d\n  a: &a [x]\nm:\n  a: *a\n"
    )
    val text = "d: &d {a: 1, b: {c: 2}}\nm: {<<: [*d, {e: 3}], a: 0}\n"
    assertEquals(parse(print(parse(text))), parse(text))
  }

  test("a << key that is not a merge key reads back as one that is not") {
    val built = MappingNode(s("<<") -> s("1"))
    assertEquals(print(built), "\"<<\": 1\n")
    assertEquals(parse(print(built)), built: Node)
    List("\"<<\": 1\n", "'<<': 1\n", "!!str << : 1\n").foreach { t =>
      assertEquals(parse(print(parse(t))), parse(t), t)
    }
    // parsed with merge keys off, the document is written as it was
    val source = "d: &d\n  a: 1\nm:\n  <<: *d\n  b: 2\n"
    assertEquals(print(parse(source, off)), source)
  }

  test("comments on a merge entry go on to the next node") {
    val on = ParseSettings.default.withComments(true)
    def printed(text: String) = {
      val out = print(parse(text, on))
      assertEquals(parse(out, on), parse(text, on))
      out
    }
    assertEquals(
      printed("d: &d {a: 1}\nm:\n  # why\n  <<: *d # inline\n  # next\n  b: 2\nz: 0\n"),
      "d: &d {a: 1}\nm:\n  a: 1\n  # why\n  # inline\n  # next\n  b: 2\nz: 0\n"
    )
    assertEquals(
      printed("m:\n  b: 2\n  # why\n  <<: {a: 1} # inline\nz: 0\n"),
      "m:\n  a: 1\n  b: 2\n  # why\n  # inline\nz: 0\n"
    )
  }
}
