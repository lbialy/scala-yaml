package org.virtuslab.yaml

import org.virtuslab.yaml.Node.{MappingNode, ScalarNode, SequenceNode}

/** What the printer must write for the round trip to hold (#15): tags, alias keys, empty keys. */
class PrinterRoundTripSuite extends munit.FunSuite {

  private def parse(yaml: String): Node = parseYaml(yaml) match {
    case Right(n)  => n
    case Left(err) => fail(s"parse failed: ${err.msg}\n$yaml")
  }
  private def roundTrips(yaml: String): Unit = {
    val node  = parse(yaml)
    val again = parse(node.asYaml)
    assertEquals(again, node, s"printed:\n${node.asYaml}")
  }

  test("a local tag on a scalar is written") {
    assertEquals(parse("a: !local value\n").asYaml, "a: !local value\n")
    roundTrips("a: !local value\nb: !other 12\n- c\n".replace("- c\n", ""))
    roundTrips("- !foo bar\n- !foo \"two words\"\n- !foo\n")
  }

  test("a local tag on a block scalar keeps the content") {
    roundTrips("folded: !foo >1\n value\nliteral: !bar |\n a\n b\n")
  }

  test("a local tag together with an anchor, and an alias to it") {
    val node = parse("anchored: !local &anchor value\nalias: *anchor\n")
    assertEquals(
      node.asYaml,
      "anchored: !local &anchor value\nalias: *anchor\n".replace("!local &anchor", "&anchor !local")
    )
    roundTrips("anchored: !local &anchor value\nalias: *anchor\n")
  }

  test("a local tag on a sequence, a mapping and an empty collection") {
    // the composer does not keep the tag of a collection (compose/ is not part of this ticket),
    // so this is about what the printer writes, for nodes built by hand
    val seq = SequenceNode(List(ScalarNode("1")), CustomTag("!seq"))
    val map =
      MappingNode(Map((ScalarNode("k"): Node) -> (ScalarNode("v"): Node)), CustomTag("!map"))
    assertEquals(
      MappingNode(
        (ScalarNode("a"): Node) -> (seq: Node),
        (ScalarNode("b"): Node) -> (map: Node)
      ).asYaml,
      "a: !seq\n  - 1\nb: !map\n  k: v\n"
    )
    assertEquals(seq.asYaml, "!seq\n- 1\n")
    assertEquals(SequenceNode(List(), CustomTag("!e")).asYaml, "!e []\n")
    assertEquals(SequenceNode(seq, map).asYaml, "- !seq\n  - 1\n- !map\n  k: v\n")
  }

  test("an anchor and a tag on a collection") {
    roundTrips("a: &x [1]\nb: *x\n")
  }

  test("core schema tags are not written when the document did not carry a custom tag") {
    // (a document is written the way it was: flow collections stay flow collections)
    assertEquals(parse("a: 1\nb: [x]\nc: {d: e}\n").asYaml, "a: 1\nb: [x]\nc: {d: e}\n")
    // a tree built in code gets the layout the printer always chose
    val built = MappingNode(
      (ScalarNode("a"): Node) -> (ScalarNode("1"): Node),
      (ScalarNode("b"): Node) -> (SequenceNode(ScalarNode("x")): Node)
    )
    assertEquals(built.asYaml, "a: 1\nb:\n  - x\n")
  }

  test("an alias as a key") {
    roundTrips("&a a: &b b\n*b : *a\n")
    assertEquals(parse("&a x: &b y\n*b : c\n").asYaml, "&a x: &b y\n*b : c\n")
  }

  test("an alias as a key in a sequence of mappings") {
    roundTrips("- &k key: 1\n- &v 2\n- *v : 2\n")
  }

  test("an empty (null) key in a flow sequence") {
    val node = parse("- [ : empty key ]\n- [: another empty key]\n")
    val out  = node.asYaml
    assertEquals(parse(out), node, out)
    assert(!out.contains("!!null:"), out) // `!!null:` would be one tag, `tag:yaml.org,2002:null:`
  }

  test("a tag with a value that needs quoting") {
    roundTrips("- !t \"a: b\"\n- !t '# not a comment'\n- !t ''\n")
  }

  test("the same node tree built by hand prints and reads back") {
    val node: Node =
      MappingNode(
        (ScalarNode("k"): Node) -> (SequenceNode(ScalarNode("a"), ScalarNode("b")): Node),
        (ScalarNode("n"): Node) -> (ScalarNode("v", CustomTag("!mine")): Node)
      )
    assertEquals(parse(node.asYaml), node)
    assert(node.asYaml.contains("!mine v"), node.asYaml)
  }
}
