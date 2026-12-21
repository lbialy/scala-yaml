package org.virtuslab.yaml
package tokenizer

import org.virtuslab.yaml.Node.ScalarNode

/** Line folding in plain, single-quoted and double-quoted scalars goes through one routine. */
class FoldingSuite extends BaseYamlSuite {

  private def value(yaml: String): String = parseYaml(yaml) match {
    case Right(ScalarNode(v, _)) => v
    case other                   => fail(s"not a scalar: $other")
  }

  private def mapValue(yaml: String): String = parseYaml(yaml) match {
    case Right(Node.MappingNode(m, _)) =>
      m.values.head match {
        case ScalarNode(v, _) => v
        case other            => fail(s"not a scalar: $other")
      }
    case other => fail(s"not a mapping: $other")
  }

  private val styles: List[(String, String => String)] = List(
    "plain"  -> identity[String],
    "single" -> ((s: String) => "'" + s + "'"),
    "double" -> ((s: String) => "\"" + s + "\"")
  )

  for ((name, wrap) <- styles) {
    test(s"$name: a line break folds into a space") {
      assertEquals(value(wrap("a\nb")), "a b")
      assertEquals(value(wrap("a\n  b")), "a b")
      assertEquals(mapValue("k: " + wrap("a\n  b")), "a b")
    }

    test(s"$name: empty lines become line feeds") {
      assertEquals(value(wrap("a\n\nb")), "a\nb")
      assertEquals(value(wrap("a\n\n\nb")), "a\n\nb")
      assertEquals(value(wrap("a\n  \n  b")), "a\nb")
    }

    test(s"$name: white space around a break is dropped") {
      assertEquals(value(wrap("a  \n  b")), "a b")
      assertEquals(value(wrap("a \t \n b")), "a b")
      assertEquals(value(wrap("a  \n  \n  b")), "a\nb")
    }

    test(s"$name: CRLF and lone CR are line breaks") {
      assertEquals(value(wrap("a\r\nb")), "a b")
      assertEquals(value(wrap("a\rb")), "a b")
      assertEquals(value(wrap("a\r\n\r\nb")), "a\nb")
      assertEquals(value(wrap("a\r\rb")), "a\nb")
      assertEquals(value(wrap("a\n\r\nb")), "a\nb")
    }

    test(s"$name: white space inside a line is kept") {
      assertEquals(value(wrap("a  b\nc")), "a  b c")
    }
  }

  test("plain: a comment line ends the scalar") {
    // the scalar is `a`: `b` is not folded into it, and as extra content it is an error
    assertEquals(value("a\n# c\n"), "a")
    assert(parseYaml("a\n# c\nb").isLeft)
    assertEquals(mapValue("k: a\n  b\n# c\n"), "a b")
  }

  test("plain: trailing white space before the end is not content") {
    assertEquals(mapValue("k: a  \n"), "a")
    assertEquals(mapValue("k: a  \n\n\n"), "a")
  }

  test("double: an escaped break is not content and keeps the white space before it") {
    assertEquals(value("\"a \\\n  b\""), "a b")
    assertEquals(value("\"a\\\n  b\""), "ab")
    assertEquals(value("\"a\\\r\n  b\""), "ab")
    assertEquals(value("\"a\\\rb\""), "ab")
  }

  test("double: empty lines after an escaped break are line feeds") {
    assertEquals(value("\"x\\\n\n  y\""), "x\ny")
    assertEquals(value("\"x\\\n\n\n  y\""), "x\n\ny")
  }

  test("double: white space produced by an escape is not trimmed") {
    assertEquals(value("\"a\\ \n b\""), "a  b")
    assertEquals(value("\"a\\t\n b\""), "a\t b")
    assertEquals(value("\"a\\u0020\n b\""), "a  b")
  }

  test("a document marker inside a quoted scalar is an error") {
    assert(parseYaml("\"a\n---\nb\"").isLeft)
    assert(parseYaml("'a\n...\nb'").isLeft)
  }
}
