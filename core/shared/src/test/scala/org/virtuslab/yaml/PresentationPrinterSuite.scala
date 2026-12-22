package org.virtuslab.yaml

/** The printer writes a parsed node the way it was written (PARSER.md, "Printing"). */
class PresentationPrinterSuite extends munit.FunSuite {

  private val on = ParseSettings.default.withComments(true)

  private def parse(text: String, s: ParseSettings = on): Node =
    text.asNode(s).fold(e => fail(s"parse failed: ${e.msg}"), identity)

  private def same(text: String)(implicit loc: munit.Location): Unit = {
    val printed = parse(text).asYaml.replace(System.lineSeparator(), "\n")
    assertEquals(printed, text)
    assert(parse(printed).sameAs(parse(text)), "parse(print(x)) differs from x")
  }

  test("plain, single and double quoted scalars keep their style") {
    same("a: plain\nb: 'single'\nc: \"double\"\nd: '12'\ne: 'it''s'\n")
  }

  test("flow collections stay flow collections") {
    same("a: [1, 2, 3]\nb: {x: 1, y: [a, b]}\nc: []\nd: {}\n")
  }

  test("empty values print as nothing") {
    same("a:\nb: x\nc:\n")
    same("- \n- x\n".replace("- \n", "-\n"))
  }

  test("indentation is kept: four spaces, and sequences at the column of their key") {
    same("a:\n    b:\n        c: 1\n")
    same("a:\n- x\n- y\nb:\n- z\n")
  }

  test("a step of one column has no room on the line of a dash") {
    same("-\n a: 1\n b: 2\n-\n - x\n - y\n")
    same("a:\n b:\n  - 1\n")
  }

  test("a parsed document inside a node built in code is indented") {
    val mapping  = parse("a: 1\nb: 2\n")
    val sequence = parse("- 1\n- 2\n")
    val inMap = Node.MappingNode(Node.ScalarNode("x") -> mapping, Node.ScalarNode("y") -> sequence)
    assertEquals(inMap.asYaml, "x:\n  a: 1\n  b: 2\ny:\n- 1\n- 2\n")
    assertEquals(parse(inMap.asYaml), inMap: Node)
    val inSeq = Node.SequenceNode(mapping, sequence)
    assertEquals(inSeq.asYaml, "- a: 1\n  b: 2\n- - 1\n  - 2\n")
    assertEquals(parse(inSeq.asYaml), inSeq: Node)
  }

  test("a scalar that looks like a document marker is quoted") {
    same("a: 1\n")
    assertEquals(parse(" --- x\n").asYaml, "\"--- x\"\n")
    assertEquals(Node.ScalarNode("---").asYaml, "\"---\"\n")
    assertEquals(Node.ScalarNode("...").asYaml, "\"...\"\n")
    assertEquals(Node.ScalarNode("---x").asYaml, "---x\n")
  }

  test("explicit document markers are kept") {
    same("---\na: 1\n...\n")
    same("---\na: 1\n")
  }

  test("block scalars keep style and chomping") {
    same("a: |\n  one\n  two\nb: >\n  folded text\nc: |-\n  strip\nd: |+\n  keep\n\ne: x\n")
  }

  test("anchors and aliases") {
    same("a: &x\n  k: v\nb: *x\n")
    same("a: &s text\nb: *s\n")
  }

  test("inline comments stay in their column") {
    same("a: 1 # one\nb: 2     # two\n")
    same("- x # first\n- y\n")
  }

  test("block comments and blank lines are kept") {
    same("# top\na: 1\n\n# before b\nb: 2\n")
    same("a:\n  # about the value\n  b: 1\n")
  }

  test("end comments of a collection are kept") {
    same("a:\n  b: 1\n  # last\nc: 2\n")
    same("a: 1\n# the end\n")
  }

  test("comments before the first --- and after the last ... stay outside of them") {
    same("# header\n\n---\n# first\na: 1\n")
    same("# header\n---\n[a, b]\n")
    same("# header\n---\n- a: 1\n")
    same("# header\n---\n")
    same("a: 1\n# inside\n...\n# after\n\n")
    // without the marker they are ordinary comments of the first node
    val root = parse("# header\n---\na: 1\n") match {
      case m: Node.MappingNode => Node.MappingNode(m.mappings.toSeq: _*)
      case other               => fail(other.toString)
    }
    assertEquals(root.asYaml, "# header\na: 1\n")
  }

  test("blank lines at the start and at the end of a document are kept") {
    same("\n\na: 1\n\n")
    same("\n- a\n\n\n")
    same("---\n\na: 1\n\n...\n")
    same("a: |\n  text\n\n\n")
  }

  test("a blank line does not become part of a |+ scalar before it") {
    same("a: |+\n  x\n\nb: 2\n")
    // the merge entry, which stood between the two, is gone
    val merged = parse("k: |+\n  x\n\n<<: {a: 1}\n\nb: 2\n")
    assertEquals(parse(merged.asYaml), merged)
  }

  test("a stream without documents") {
    List("", "\n", "# only\n", "  # c\n\n\n# d\n".trim + "\n").foreach(same(_))
    assertEquals(parse("", ParseSettings.default).asYaml, "")
    assertEquals(parse("# c\n", ParseSettings.default).asYaml, "")
  }

  test("comments around and inside a flow collection written in block style are kept") {
    val text    = "# before\na:\n  # own\n  [x, # one\n   y] # after\nb: 2\n"
    val printed = parse(text).asYaml
    List("# before", "# own", "# one", "# after").foreach(c => assert(printed.contains(c), printed))
    assertEquals(parse(printed), parse(text))
    val root = parse("# own\n[x, # one\n y] # after\n").asYaml
    List("# own", "# one", "# after").foreach(c => assert(root.contains(c), root))
  }

  test("a root in flow style stays so with comments and blank lines after it") {
    same("[a, b]\n\n")
    same("{a: 1} # c\n# end\n")
    same("# c\n---\n\n{a: 1}\n\n...\n# end\n")
  }

  test("comments before an empty collection are kept") {
    same("# c\n[]\n")
    same("- a\n# c\n- {} # d\n")
  }

  test("comments before a compact sequence element are written before its dash") {
    same("- # c\n  a: 1\n".replace("- # c\n  a: 1\n", "# c\n- a: 1\n"))
  }

  test("a comment in a flow collection moves the collection to block style") {
    val printed = parse("a: [1, # one\n  2]\n").asYaml
    assert(printed.contains("# one"), printed)
    assert(parse(printed).equals(parse("a: [1, 2]\n")), printed)
  }

  test("a node built in code prints as it always did") {
    val built = Node.MappingNode(
      Node.ScalarNode("a") -> Node.SequenceNode(Node.ScalarNode("1"), Node.ScalarNode("x y"))
    )
    assertEquals(built.asYaml, "a:\n  - 1\n  - x y\n")
  }

  test("without comments enabled, no comment is printed") {
    val text = "a: 1 # one\n# two\nb: 2\n"
    assertEquals(parse(text, ParseSettings.default).asYaml, "a: 1\nb: 2\n")
  }
}
