package org.virtuslab.yaml
package tokenizer

import org.virtuslab.yaml.internal.load.parse.Anchor
import org.virtuslab.yaml.internal.load.parse.EventKind._
import org.virtuslab.yaml.internal.load.parse.NodeEventMetadata

/** Plain scalars that start with an indicator, and `:` in flow collections; indentless sequences. */
class PlainIndicatorSuite extends BaseYamlSuite {

  private def simple(node: Node): Any = node match {
    case Node.ScalarNode(v, _)    => v
    case Node.SequenceNode(ns, _) => ns.map(simple).toList
    case Node.MappingNode(ms, _)  => ms.toList.map { case (k, v) => simple(k) -> simple(v) }
  }

  private def parsed(yaml: String): Either[YamlError, Any] = parseYaml(yaml).map(simple)

  test("a plain scalar may start with `:` followed by a plain character") {
    assertEquals(parsed("::vector"), Right("::vector"))
    assertEquals(parsed("- ::vector\n- :x\n"), Right(List("::vector", ":x")))
    assertEquals(parsed("a: :x"), Right(List("a" -> ":x")))
  }

  test("... in a flow collection too") {
    assertEquals(parsed("[:x]"), Right(List(":x")))
    assertEquals(
      parsed("[ ::vector, \": - ()\", -123 ]"),
      Right(List("::vector", ": - ()", "-123"))
    )
    assertEquals(parsed("{a: :b}"), Right(List("a" -> ":b")))
    assertEquals(parsed("[a, :b, c]"), Right(List("a", ":b", "c")))
  }

  test("`-` and `?` followed by a plain character start a plain scalar") {
    assertEquals(parsed("- -123\n- -x\n"), Right(List("-123", "-x")))
    assertEquals(parsed("[-123, -x]"), Right(List("-123", "-x")))
    assertEquals(parsed("-"), Right(List("")))
  }

  test("`:` is the value indicator before a blank, the end, or a flow indicator") {
    assertEquals(parsed("{a: b}"), Right(List("a" -> "b")))
    assertEquals(parsed("{a:}"), Right(List("a" -> "")))
    assertEquals(parsed("{a:, b: c}"), Right(List("a" -> "", "b" -> "c")))
    assertEquals(parsed("[a:]"), Right(List(List("a" -> ""))))
    assertEquals(parsed("a:"), Right(List("a" -> "")))
  }

  test("`:` inside a plain scalar does not end it") {
    assertEquals(parsed("[a:b]"), Right(List("a:b")))
    assertEquals(parsed("{a:b}"), Right(List("a:b" -> "")))
    assertEquals(parsed("a:b"), Right("a:b"))
    assertEquals(parsed("- http://example.com/foo#bar"), Right(List("http://example.com/foo#bar")))
  }

  test("`:` right after a quoted scalar or a flow collection is a value indicator") {
    assertEquals(parsed("{\"a\":1}"), Right(List("a" -> "1")))
    assertEquals(parsed("{'a':b, \"c\":[d]}"), Right(List("a" -> "b", "c" -> List("d"))))
    assertEquals(parsed("[\"a\":b]"), Right(List(List("a" -> "b"))))
    assertEquals(parsed("{ \"foo\" # comment\n  :bar }"), Right(List("foo" -> "bar")))
    assertEquals(parsed("{ \"foo\"\n  :bar }"), Right(List("foo" -> "bar")))
  }

  test("a plain scalar followed by `:` and a character is one scalar, not a key") {
    assertEquals(parsed("{ foo :bar }"), Right(List("foo :bar" -> "")))
    assertEquals(parsed("[foo :bar]"), Right(List("foo :bar")))
  }

  test("an anchor or a tag before an indentless sequence") {
    assertEquals(
      "---\nseq:\n &anchor\n- a\n- b\n".events,
      Right(
        List(
          StreamStart,
          DocumentStart(explicit = true),
          MappingStart(),
          Scalar("seq"),
          SequenceStart(metadata = NodeEventMetadata(Anchor("anchor"))),
          Scalar("a"),
          Scalar("b"),
          SequenceEnd,
          MappingEnd,
          DocumentEnd(),
          StreamEnd
        )
      )
    )
    assertEquals(
      "k: !!seq\n- a\n".events,
      Right(
        List(
          StreamStart,
          DocumentStart(),
          MappingStart(),
          Scalar("k"),
          SequenceStart(metadata = NodeEventMetadata(Tag.seq)),
          Scalar("a"),
          SequenceEnd,
          MappingEnd,
          DocumentEnd(),
          StreamEnd
        )
      )
    )
    assertEquals(
      "k: &a !!seq\n- a\n- b\nl: 1\n".events.map(_.count(_ == SequenceEnd)),
      Right(1)
    )
  }

  test("an indentless sequence without attributes is unchanged") {
    assertEquals(parsed("a:\n- x\n- y\nb: 1\n"), Right(List("a" -> List("x", "y"), "b" -> "1")))
  }
}
