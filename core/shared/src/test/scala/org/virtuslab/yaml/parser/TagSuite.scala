package org.virtuslab.yaml
package parser

import org.virtuslab.yaml.internal.load.parse.Anchor
import org.virtuslab.yaml.internal.load.parse.EventKind
import org.virtuslab.yaml.internal.load.parse.EventKind._
import org.virtuslab.yaml.internal.load.parse.NodeEventMetadata
import org.virtuslab.yaml.internal.load.reader.token.ScalarStyle

class TagSuite extends BaseYamlSuite {
  // from test 6WLZ
  test("two documents and global tag") {
    val yaml = """|!foo "bar"
                  |...
                  |# Global
                  |%TAG ! tag:example.com,2000:app/
                  |---
                  |!foo "bar"
                  |""".stripMargin

    val expectedEvents = List(
      StreamStart,
      DocumentStart(),
      Scalar("bar", ScalarStyle.DoubleQuoted, NodeEventMetadata(CustomTag("!foo"))),
      DocumentEnd(explicit = true),
      DocumentStart(explicit = true),
      Scalar(
        "bar",
        ScalarStyle.DoubleQuoted,
        NodeEventMetadata(CustomTag("tag:example.com,2000:app/foo"))
      ),
      DocumentEnd(),
      StreamEnd
    )
    assertEquals(yaml.events, Right(expectedEvents))
  }

  // from test 9HCY: a directive after a document needs the `...` that ends it
  test("scalar before directive") {
    val yaml = """|!foo "bar"
                  |%TAG ! tag:example.com,2000:app/
                  |---
                  |!foo "bar"
                  |""".stripMargin
    assert(yaml.events.isLeft)
    assert(parseYaml(yaml).isLeft)
    val ended = yaml.replace("\n%TAG", "\n...\n%TAG")
    assert(ended.events.isRight, ended.events.toString)
  }

  // from test 6CK3
  test("primary, secondary and named tag handle") {
    val yaml = """|%TAG !e! tag:example.com,2000:app/
                  |---
                  |- !local foo
                  |- !!str bar
                  |- !e!tag%21 baz
                  |""".stripMargin
    val expectedEvents = List(
      StreamStart,
      DocumentStart(explicit = true),
      SequenceStart(),
      Scalar("foo", metadata = NodeEventMetadata(CustomTag("!local"))),
      Scalar("bar", metadata = NodeEventMetadata(CoreSchemaTag("tag:yaml.org,2002:str"))),
      Scalar("baz", metadata = NodeEventMetadata(CustomTag("tag:example.com,2000:app/tag!"))),
      SequenceEnd,
      DocumentEnd(),
      StreamEnd
    )
    assertEquals(yaml.events, Right(expectedEvents))
  }

  // from test 8MK2
  test("plain scalar with non specific tag") {
    val yaml = """|! a
                  |""".stripMargin
    val expectedEvents = List(
      StreamStart,
      DocumentStart(),
      Scalar("a", metadata = NodeEventMetadata(CustomTag("!"))),
      DocumentEnd(),
      StreamEnd
    )
    assertEquals(yaml.events, Right(expectedEvents))
  }

  private def kinds(yaml: String): List[EventKind] =
    yaml.events.fold(e => fail(e.msg), _.toList).filter {
      case StreamStart | StreamEnd | _: DocumentStart | _: DocumentEnd => false
      case _                                                           => true
    }

  private def meta(uri: String): NodeEventMetadata =
    NodeEventMetadata(
      if (Tag.coreSchemaValues.contains(uri)) CoreSchemaTag(uri) else CustomTag(uri)
    )
  private def core(name: String): NodeEventMetadata = meta(s"tag:yaml.org,2002:$name")
  private def plain(value: String, metadata: NodeEventMetadata = NodeEventMetadata.empty) =
    Scalar(value, metadata = metadata)

  // from test 7FWL
  test("a verbatim tag is its content") {
    assertEquals(
      kinds("!<tag:yaml.org,2002:str> foo :\n  !<!bar> baz\n"),
      List(MappingStart(), plain("foo", core("str")), plain("baz", meta("!bar")), MappingEnd)
    )
    // delivered as it is: no resolution against %TAG, no decoding
    assertEquals(
      kinds("%TAG ! tag:x,2000:\n---\n!<!a%21> b\n"),
      List(plain("b", meta("!a%21")))
    )
    assertEquals(
      kinds("--- !<tag:clarkevans.com,2002:invoice>\na: 1\n"),
      List(
        MappingStart(meta("tag:clarkevans.com,2002:invoice")),
        plain("a"),
        plain("1"),
        MappingEnd
      )
    )
    assertEquals(
      kinds("[!<!a>, !<!b>]"),
      List(
        SequenceStart(flow = true),
        plain("", meta("!a")),
        plain("", meta("!b")),
        SequenceEnd
      )
    )
    List("!<> a", "!<!> a", "!<!a a", "!<!a>b", "!<!a").foreach(y => assert(y.events.isLeft, y))
  }

  test("the non-specific tag, on every kind of node and at the end of a line or of the input") {
    val ns = meta("!")
    assertEquals(kinds("!"), List(plain("", ns)))
    assertEquals(kinds("!\n"), List(plain("", ns)))
    assertEquals(kinds("!\t12"), List(plain("12", ns)))
    assertEquals(
      kinds("- ! 12\n- ! [!, ! a]\n- ! {a: !}\n- !\n  b: c\n"),
      List(
        SequenceStart(),
        plain("12", ns),
        SequenceStart(ns, flow = true),
        plain("", ns),
        plain("a", ns),
        SequenceEnd,
        MappingStart(ns, flow = true),
        plain("a"),
        plain("", ns),
        MappingEnd,
        MappingStart(ns),
        plain("b"),
        plain("c"),
        MappingEnd,
        SequenceEnd
      )
    )
  }

  // from tests EHF6, FH7J and WZ62
  test("tags on empty nodes and before flow indicators") {
    assertEquals(kinds("!!str"), List(plain("", core("str"))))
    assertEquals(
      kinds("[!!str, a, !!int 1, !!str]"),
      List(
        SequenceStart(flow = true),
        plain("", core("str")),
        plain("a"),
        plain("1", core("int")),
        plain("", core("str")),
        SequenceEnd
      )
    )
    assertEquals(
      kinds("{a: !!str, !!str : bar, !x c: !y}"),
      List(
        MappingStart(flow = true),
        plain("a"),
        plain("", core("str")),
        plain("", core("str")),
        plain("bar"),
        plain("c", meta("!x")),
        plain("", meta("!y")),
        MappingEnd
      )
    )
    assertEquals(
      kinds("!!null : a\nb: !!str\n!!str : !!null\n"),
      List(
        MappingStart(),
        plain("", core("null")),
        plain("a"),
        plain("b"),
        plain("", core("str")),
        plain("", core("str")),
        plain("", core("null")),
        MappingEnd
      )
    )
    // a tag stands between the entries without a value of a flow mapping, too
    assertEquals(
      kinds("{!x a, b}"),
      List(
        MappingStart(flow = true),
        plain("a", meta("!x")),
        plain(""),
        plain("b"),
        plain(""),
        MappingEnd
      )
    )
  }

  test("a %TAG handle redefined between documents") {
    val yaml = """|%TAG !e! tag:one,2000:
                  |---
                  |!e!a x
                  |...
                  |%TAG !e! tag:two,2000:
                  |%TAG !! tag:three,2000:
                  |---
                  |- !e!a y
                  |- !!str z
                  |...
                  |---
                  |!!str w
                  |""".stripMargin
    assertEquals(
      kinds(yaml),
      List(
        plain("x", meta("tag:one,2000:a")),
        SequenceStart(),
        plain("y", meta("tag:two,2000:a")),
        plain("z", meta("tag:three,2000:str")),
        SequenceEnd,
        plain("w", core("str"))
      )
    )
    // a handle is gone with its document
    assert("%TAG !e! tag:one,2000:\n---\n!e!a x\n---\n!e!a y\n".events.isLeft)
    // one directive for each handle in a document
    assert("%TAG ! !a\n%TAG ! !b\n---\nx\n".events.isLeft)
  }

  test("percent escapes of a tag suffix are UTF-8, and a plus is a plus") {
    assertEquals(kinds("!a%C3%A9%2C x"), List(plain("x", meta("!a\u00e9,"))))
    assertEquals(kinds("!!a+b x"), List(plain("x", core("a+b"))))
    assert("!a%zz x".events.isLeft)
    assert("!a%2 x".events.isLeft)
  }

  test("malformed tags and tag directives") {
    List(
      "!! a",
      "!e! a",
      "!!str !!int 1",
      "- &a b\n- !!str *a",
      "%TAG !e tag:x\n---\na",
      "%TAG !e",
      "%TAG !e!\n---\na",
      "!a{b} c",
      "[!a[b]]"
    ).foreach(y => assert(y.events.isLeft, y))
  }

  // from test J7PZ
  test("ordered mapping tag") {
    val yaml = """|--- !!omap
                  |- Mark McGwire: 65
                  |- Sammy Sosa: 63
                  |- Ken Griffy: 58
                  |""".stripMargin
    val expectedEvents = List(
      StreamStart,
      DocumentStart(explicit = true),
      SequenceStart(NodeEventMetadata(CustomTag("tag:yaml.org,2002:omap"))),
      MappingStart(),
      Scalar("Mark McGwire"),
      Scalar("65"),
      MappingEnd,
      MappingStart(),
      Scalar("Sammy Sosa"),
      Scalar("63"),
      MappingEnd,
      MappingStart(),
      Scalar("Ken Griffy"),
      Scalar("58"),
      MappingEnd,
      SequenceEnd,
      DocumentEnd(),
      StreamEnd
    )
    assertEquals(yaml.events, Right(expectedEvents))
  }

  // from test CC74
  test("another named tag") {
    val yaml = """|%TAG !e! tag:example.com,2000:app/
                  |---
                  |- !e!foo "bar"
                  |""".stripMargin
    val expectedEvents = List(
      StreamStart,
      DocumentStart(explicit = true),
      SequenceStart(),
      Scalar(
        "bar",
        ScalarStyle.DoubleQuoted,
        NodeEventMetadata(CustomTag("tag:example.com,2000:app/foo"))
      ),
      SequenceEnd,
      DocumentEnd(),
      StreamEnd
    )
    assertEquals(yaml.events, Right(expectedEvents))
  }

  // from test LHL4
  test("invalid tag") {
    val yaml = """|---
                  |!invalid{}tag scalar
                  |""".stripMargin

    assert(yaml.events.isLeft)
  }
}
