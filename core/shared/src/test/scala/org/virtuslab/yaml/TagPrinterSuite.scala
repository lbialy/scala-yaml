package org.virtuslab.yaml

import org.virtuslab.yaml.internal.dump.present.TagFormat

/** Tags in `Node` and in the printer's output (PARSER.md, "Batch 2", Tags). */
class TagPrinterSuite extends munit.FunSuite {

  private def parse(text: String): Node =
    parseYaml(text).fold(e => fail(s"parse failed: ${e.msg}\n$text"), identity)

  private def print(node: Node): String = node.asYaml.replace(System.lineSeparator(), "\n")

  private def tagOf(text: String): Tag = parse(text).tag

  private def same(text: String)(implicit loc: munit.Location): Unit = {
    assertEquals(print(parse(text)), text)
    assert(parse(print(parse(text))).sameAs(parse(text)))
  }

  private def printsAs(text: String, expected: String)(implicit loc: munit.Location): Unit = {
    val node = parse(text)
    assertEquals(print(node), expected)
    assertEquals(parse(print(node)), node)
  }

  private val yaml = "tag:yaml.org,2002:"

  test("a core schema URI is a CoreSchemaTag, however it was written") {
    assertEquals(tagOf("!!str 1"), Tag.str)
    assertEquals(tagOf(s"!<${yaml}str> 1"), Tag.str)
    assertEquals(tagOf(s"%TAG !y! $yaml\n---\n!y!str 1"), Tag.str)
    assertEquals(tagOf(s"%TAG ! ${yaml}\n---\n!int 1"), Tag.int)
  }

  test("every other URI is a CustomTag of the URI, the YAML 1.1 types included") {
    List("binary", "timestamp", "merge").foreach { t =>
      assertEquals(tagOf(s"!!$t x"), CustomTag(yaml + t): Tag)
    }
    assertEquals(tagOf("!<tag:e.com,2000:x> 1"), CustomTag("tag:e.com,2000:x"): Tag)
    assertEquals(tagOf("!<!foo> 1"), CustomTag("!foo"): Tag)
    assertEquals(tagOf("!foo 1"), CustomTag("!foo"): Tag)
  }

  test("core tags") {
    same("!!str 12\n")
    same("a: !!int \"12\"\nb: !!float 1\nc: !!str\nd: !!null\n")
    same("- !!str\n- !!null\n- !!bool true\n- !!str |\n  x\n")
    printsAs(s"!<${yaml}str> 12\n", "!!str 12\n")
  }

  test("YAML 1.1 types use the secondary handle") {
    same("!!binary aGk=\n")
    same("a: !!timestamp 2001-12-14\nb: !!binary |\n  aGk=\n")
    printsAs(s"!<${yaml}binary> aGk=\n", "!!binary aGk=\n")
  }

  test("local tags are written as they are") {
    same("a: !foo x\nb: !foo 12\nc: !foo\nd: !foo 'x'\n")
    same("a: [!foo x, !bar, !foo 1]\nb: {!foo x: !bar, k: !foo}\n")
    printsAs("!<!foo> x\n", "!foo x\n")
    printsAs("%TAG !m! !my-\n---\n!m!light x\n", "---\n!my-light x\n")
  }

  test("a tag as the whole key is separated from the colon") {
    same("!foo : x\n&a : y\n")
    same("{!foo : x, k: y}\n")
  }

  test("a URI that a %TAG directive resolved is written in the verbatim form") {
    printsAs(
      "%TAG !e! tag:example.com,2000:app/\n---\n- !e!foo \"bar\"\n",
      "---\n- !<tag:example.com,2000:app/foo> \"bar\"\n"
    )
    printsAs("%TAG !! tag:x,2000:\n---\n!!int 1 - 3\n", "---\n!<tag:x,2000:int> 1 - 3\n")
    same("!<tag:x,2000:a> b\n")
  }

  test("characters a shorthand cannot hold are percent-encoded") {
    printsAs("!a%21b x\n", "!a%21b x\n")
    printsAs("!<!e!a> x\n", "!e%21a x\n") // `!e!a` would be the handle `!e!`
    printsAs("!a%20b%2C%C3%A9 x\n", "!a%20b%2C%C3%A9 x\n")
    printsAs("!a%25b x\n", "!a%25b x\n")
    printsAs("!!a%5Bb%5D x\n", "!!a%5Bb%5D x\n")
  }

  test("the forms of TagFormat") {
    assertEquals(TagFormat.format("!"), "!")
    assertEquals(TagFormat.format("!a.b.C$D"), "!a.b.C$D")
    assertEquals(TagFormat.format(s"${yaml}set"), "!!set")
    assertEquals(TagFormat.format(yaml), s"!<$yaml>")
    assertEquals(TagFormat.format("tag:x,2000:a!b[c]"), "!<tag:x,2000:a!b[c]>")
    // cannot be written verbatim: the encoded form is the closest
    assertEquals(TagFormat.format("tag:x,2000:a b"), "!<tag:x,2000:a%20b>")
    assertEquals(TagFormat.format("!\ud83d\ude00"), "!%F0%9F%98%80")
  }

  test("tags on nodes built in code") {
    val n = Node.SequenceNode(
      new Node.ScalarNode("12", CustomTag(s"${yaml}binary")),
      new Node.ScalarNode("", CustomTag("!x")),
      new Node.ScalarNode("x", CustomTag("tag:e.com,2000:y"))
    )
    assertEquals(print(n), "- !!binary \"12\"\n- !x \"\"\n- !<tag:e.com,2000:y> x\n")
    assertEquals(parse(print(n)), n: Node)
  }

  test("a tagged plain value that a flow collection or a plain scalar cannot hold is quoted") {
    val n = new Node.ScalarNode(
      "a: b",
      CustomTag("!x"),
      None,
      Presentation.empty.withScalarStyle(ScalarStyle.Plain)
    )
    assertEquals(print(n), "!x \"a: b\"\n")
  }
}
