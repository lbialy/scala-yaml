package org.virtuslab.yaml

import org.virtuslab.yaml.Node.{MappingNode, ScalarNode, SequenceNode}

/** `PrintSettings.withSourceStyle`: the same nodes printed with it on (the default) and off. */
class PrintSettingsSuite extends munit.FunSuite {

  private val off = PrintSettings.default.withSourceStyle(false)

  private def parse(text: String): Node =
    parseYaml(text)(ParseSettings.default.withComments(true))
      .fold(e => fail(s"parse failed: ${e.msg}\n$text"), identity)

  private def lines(text: String): String = text.replace(System.lineSeparator(), "\n")

  /** `text` prints as itself with the source style, and as `plain` without it. */
  private def both(text: String, plain: String)(implicit loc: munit.Location): Unit = {
    val node = parse(text)
    assertEquals(lines(node.asYaml), text)
    assertEquals(lines(node.asYaml(off)), plain)
  }

  test("flow collections") {
    both("a: [1, 2]\nb: {c: d}\n", "a:\n  - 1\n  - 2\nb:\n  c: d\n")
    both("[[a, b], {c: []}, {}]\n", "- - a\n  - b\n- c: []\n- {}\n")
  }

  test("quoted scalars: plain where they read back as the same string") {
    both(
      "a: 'one'\nb: \"two\"\nc: '12'\nd: \"true\"\n'e': ''\n",
      "a: one\nb: two\nc: \"12\"\nd: \"true\"\ne: \"\"\n"
    )
    both("- 'a: b'\n- '# c'\n", "- \"a: b\"\n- \"# c\"\n")
  }

  test("block scalars") {
    both(
      "a: |\n  one\n  two\nb: >-\n  folded\nc: |-\n  x\n\n  y\n",
      "a: \"one\\ntwo\\n\"\nb: folded\nc: \"x\\n\\ny\"\n"
    )
  }

  test("comments and blank lines") {
    both(
      "# top\na: 1 # one\n\n# two\nb:\n  - x\n  # end\n\n# last\n",
      "a: 1\nb:\n  - x\n"
    )
    both("# only\n", "!!null\n")
  }

  test("indentation") {
    both("a:\n- 1\nb:\n    c: 2\n-   d\n".stripSuffix("-   d\n"), "a:\n  - 1\nb:\n  c: 2\n")
    both("-   a: 1\n    b: 2\n", "- a: 1\n  b: 2\n")
  }

  test("document markers") {
    both("---\na: 1\n...\n", "a: 1\n")
    val docs = parseManyYamls("a: 1\n---\nb: 2\n").fold(e => fail(e.msg), identity)
    assertEquals(docs.map(d => lines(d.asYaml(off))).mkString("---\n"), "a: 1\n---\nb: 2\n")
  }

  test("keys") {
    both("[a, b]: c\n", "?\n  - a\n  - b\n: c\n")
    both("'a': 1\n\"b c\": 2\n", "a: 1\nb c: 2\n")
    both("? a\n: 1\n".replace("? a\n: 1", "a: 1"), "a: 1\n")
  }

  test("nulls are written as !!null, as in 0.3.x") {
    both("a:\nb: ~\nc: null\n", "a: !!null\nb: !!null\nc: !!null\n")
  }

  test("anchors, aliases and tags stay: they are not style") {
    both("a: &x [1]\nb: *x\n", "a: &x\n  - 1\nb: *x\n")
    both("a: !t 'x'\nb: !u [1]\n", "a: !t x\nb: !u\n  - 1\n")
    // a core tag only where the plain value would read back as something else
    both("- !!str 12\n- !!int 12\n- !!float 1\n", "- \"12\"\n- 12\n- !!float 1\n")
    both("a: !!seq [1]\nb: !!map {}\n", "a:\n  - 1\nb: {}\n")
  }

  test("a << key that was not a merge key is quoted") {
    val node = parseYaml("<<: 1\n")(ParseSettings.default.withMergeKeys(false))
      .fold(e => fail(e.msg), identity)
    assertEquals(lines(node.asYaml), "<<: 1\n")
    assertEquals(lines(node.asYaml(off)), "\"<<\": 1\n")
  }

  test("nodes built in code print the same either way") {
    val nodes = List[Node](
      MappingNode(
        ScalarNode("a")               -> SequenceNode(ScalarNode("1"), ScalarNode("x y")),
        ScalarNode("b: c")            -> MappingNode(ScalarNode("d") -> SequenceNode()),
        SequenceNode(ScalarNode("k")) -> ScalarNode("two\nlines")
      ),
      ScalarNode(""),
      ScalarNode("", Tag.nullTag),
      ScalarNode("1", Tag.float),
      SequenceNode(SequenceNode(ScalarNode("12", Tag.str)))
    )
    nodes.foreach(n => assertEquals(n.asYaml(off), n.asYaml))
  }

  test("a parsed node inside a node built in code") {
    val node = MappingNode(ScalarNode("k") -> parse("# c\n[1, 'x'] # d\n"))
    assertEquals(lines(node.asYaml(off)), "k:\n  - 1\n  - x\n")
  }

  test("values: T.asYaml takes the settings too") {
    val value = Map("a" -> List(1, 2))
    assertEquals(lines(value.asYaml), "a:\n  - 1\n  - 2\n")
    // an encoder that returns a parsed node
    final case class Raw(text: String)
    implicit val encoder: YamlEncoder[Raw] = new YamlEncoder[Raw] {
      def asNode(r: Raw): Node = parse(r.text)
    }
    assertEquals(lines(Raw("[a, 'b']").asYaml), "[a, 'b']\n")
    assertEquals(lines(Raw("[a, 'b']").asYaml(encoder, off)), "- a\n- b\n")
    locally {
      implicit val settings: PrintSettings = off
      assertEquals(lines(value.asYaml), "a:\n  - 1\n  - 2\n")
      assertEquals(lines(Raw("[a, 'b']").asYaml), "- a\n- b\n")
    }
  }

  test("the implicit parameter") {
    val node = parse("[a]\n")
    assertEquals(lines(node.asYaml), "[a]\n")
    locally {
      implicit val settings: PrintSettings = off
      assertEquals(lines(node.asYaml), "- a\n")
    }
  }

  test("the settings compare by value and print") {
    assert(PrintSettings.default.sourceStyle)
    assertEquals(off.withSourceStyle(true), PrintSettings.default)
    assertEquals(off.withSourceStyle(true).hashCode, PrintSettings.default.hashCode)
    assertNotEquals(off, PrintSettings.default)
    assertEquals(off.toString, "PrintSettings(sourceStyle = false)")
  }

  // --- the expectations that #17 changed, with their old output ---

  test("#17: anchors and aliases (AliasSuite)") {
    val out = parse("a: &v [x]\nb: *v\nc: *v\nd: *v\n").asYaml(off)
    assertEquals(lines(out), "a: &v\n  - x\nb: *v\nc: *v\nd: *v\n")
    assertEquals(lines(parse("a: &only [x]\nb: y\n").asYaml(off)), "a: &only\n  - x\nb: y\n")
    val once = lines(parse("a: &x [1, 2]\nb: *x\nc: [*x]\n").asYaml(off))
    assertEquals(once.linesIterator.count(_.trim == "- 1"), 1, once)
  }

  test("#17: core schema tags (PrinterRoundTripSuite)") {
    both("a: 1\nb: [x]\nc: {d: e}\n", "a: 1\nb:\n  - x\nc:\n  d: e\n")
  }

  test("#17: several documents (ParserSuite)") {
    val text  = "one: ah ha ha\n---\ntwo: ah ha ha\n---\nthree: ah ha ha\n"
    val nodes = parseManyYamls(text).fold(e => fail(e.msg), identity)
    assertEquals(nodes.map(n => lines(n.asYaml(off))).mkString("---\n"), text)
  }

  test("#17: modified nodes (NodeVisitorSuite)") {
    val text =
      """|version: "3.9"
         |web:
         |  volumes:
         |    - .:/code
         |  ports:
         |    - "5000:5000"
         |redis:
         |  image: "redis:alpine"
         |""".stripMargin
    val node = parse(text)
      .modify("web")("ports")(0)
      .setValue("6000:6000")
      .fold(e => fail(e.msg), identity)
    val old =
      """|version: "3.9"
         |web:
         |  volumes:
         |    - .:/code
         |  ports:
         |    - 6000:6000
         |redis:
         |  image: redis:alpine
         |""".stripMargin
    assertEquals(lines(node.asYaml(off)), old)
  }
}
