package org.virtuslab.yaml
package tokenizer

import org.virtuslab.yaml.Node.MappingNode
import org.virtuslab.yaml.Node.ScalarNode

/** Block scalars: leading empty lines, folding, chomping, indentation. */
class BlockScalarSuite extends BaseYamlSuite {

  private def scalar(yaml: String): String = parseYaml(yaml) match {
    case Right(ScalarNode(v, _)) => v
    case other                   => fail(s"not a scalar: $other")
  }

  /** The values of a mapping, as strings. */
  private def values(yaml: String): List[String] = parseYaml(yaml) match {
    case Right(MappingNode(m, _)) =>
      m.values.toList.map {
        case ScalarNode(v, _) => v
        case other            => fail(s"not a scalar: $other")
      }
    case other => fail(s"not a mapping: $other")
  }

  private def a(yaml: String): String = values(yaml).head

  /** The scalar at the end of a path of mapping keys. */
  private def at(yaml: String, keys: String*): String = {
    def go(node: Node, path: List[String]): String = (node, path) match {
      case (ScalarNode(v, _), Nil) => v
      case (MappingNode(m, _), k :: rest) =>
        go(m.collectFirst { case (ScalarNode(`k`, _), v) => v }.getOrElse(fail(s"no key $k")), rest)
      case other => fail(s"unexpected $other")
    }
    go(parseYaml(yaml).fold(e => fail(e.msg), identity), keys.toList)
  }

  private def isError(yaml: String): Boolean = parseYaml(yaml).isLeft

  // bug 7
  test("leading empty lines are content") {
    assertEquals(a("a: |\n\n  x\n"), "\nx\n")
    assertEquals(a("a: |\n\n\n  x\n"), "\n\nx\n")
    assertEquals(a("a: >\n\n  x\n"), "\nx\n")
    assertEquals(a("a: |\n \n  \n  x\n"), "\n\nx\n")
    assertEquals(scalar("--- |\n\ntext\n"), "\ntext\n")
  }

  // bug 9
  test("trailing spaces of a content line are content") {
    assertEquals(a("a: >\n  x  \n"), "x  \n")
    assertEquals(a("a: |\n  x  \n"), "x  \n")
    assertEquals(a("a: >\n  x  \n  y\n"), "x   y\n")
    assertEquals(a("a: |-\n  x \t\n"), "x \t")
  }

  // bug 22
  test("an empty block scalar does not swallow the next key") {
    assertEquals(values("a: >\n  \n\nb: 1\n"), List("", "1"))
    assertEquals(values("a: |\n\nb: 1\n"), List("", "1"))
    assertEquals(values("a: >\nb: 1\n"), List("", "1"))
    assertEquals(values("a: |+\n\nb: 1\n"), List("\n", "1"))
  }

  test("chomping of a literal scalar") {
    assertEquals(a("a: |\n  x\n\n\n"), "x\n")
    assertEquals(a("a: |-\n  x\n\n\n"), "x")
    assertEquals(a("a: |+\n  x\n\n\n"), "x\n\n\n")
    assertEquals(values("a: |+\n  x\n\nb: 1\n"), List("x\n\n", "1"))
    assertEquals(values("a: |-\n  x\n\nb: 1\n"), List("x", "1"))
  }

  test("chomping of a folded scalar") {
    assertEquals(a("a: >\n  x\n  y\n\n\n"), "x y\n")
    assertEquals(a("a: >-\n  x\n  y\n\n\n"), "x y")
    assertEquals(a("a: >+\n  x\n  y\n\n\n"), "x y\n\n\n")
  }

  test("chomping of a scalar without content") {
    assertEquals(values("a: |\n\n\nb: 1\n"), List("", "1"))
    assertEquals(values("a: |-\n\n\nb: 1\n"), List("", "1"))
    assertEquals(values("a: |+\n\n\nb: 1\n"), List("\n\n", "1"))
    assertEquals(a("a: >+\n\n"), "\n")
  }

  test("folding") {
    assertEquals(a("a: >\n  a\n  b\n"), "a b\n")
    assertEquals(a("a: >\n  a\n\n  b\n"), "a\nb\n")
    assertEquals(a("a: >\n  a\n\n\n  b\n"), "a\n\nb\n")
  }

  test("more indented lines of a folded scalar keep their line breaks") {
    assertEquals(a("a: >\n  a\n   b\n  c\n"), "a\n b\nc\n")
    assertEquals(a("a: >\n  a\n\n   b\n\n  c\n"), "a\n\n b\n\nc\n")
    assertEquals(a("a: >\n  a\n  \tb\n  c\n"), "a\n\tb\nc\n")
    assertEquals(a("a: >2\n   b\n  a\n"), " b\na\n")
  }

  test("literal scalars keep every line break") {
    assertEquals(a("a: |\n  a\n   b\n\n  c\n"), "a\n b\n\nc\n")
  }

  test("empty lines with fewer spaces than the indentation are empty") {
    assertEquals(a("a: |\n    x\n \n    y\n"), "x\n\ny\n")
  }

  test("a line of spaces beyond the indentation is content") {
    assertEquals(a("a: |\n  x\n   \n  y\n"), "x\n \ny\n")
    assertEquals(a("a: |\n  x\n   \n"), "x\n \n")
  }

  test("indentation indicator counts from the parent") {
    assertEquals(a("a: |1\n  x\n"), " x\n")
    assertEquals(a("a: |2\n    x\n"), "  x\n")
    assertEquals(at("a:\n  b: |2\n      x\n", "a", "b"), "  x\n")
    assertEquals(scalar("--- |1\n  x\n"), " x\n")
    assertEquals(a("a: |-2\n  x\n"), "x")
    assertEquals(a("a: |2-\n  x\n"), "x")
    assertEquals(a("a: |+1\n  x\n\n"), " x\n\n")
  }

  test("leading empty lines may be longer than an explicit indentation") {
    assertEquals(a("a: |1\n    \n  x\n"), "   \n x\n")
  }

  test("a block scalar in a sequence") {
    val Right(Node.SequenceNode(nodes, _)) = parseYaml(
      "- |\n detected\n- >\n \n  \n  # detected\n- |1\n  explicit\n- >\n detected\n"
    ): @unchecked
    assertEquals(
      nodes.map { case ScalarNode(v, _) => v; case other => fail(s"$other") },
      List("detected\n", "\n\n# detected\n", " explicit\n", "detected\n")
    )
  }

  test("the scalar ends at a line indented less, a comment line or a document marker") {
    assertEquals(values("a: |\n  x\n# comment\nb: 1\n"), List("x\n", "1"))
    assertEquals(at("a:\n  b: |\n    x\n  c: 1\n", "a", "b"), "x\n")
    assertEquals(at("a:\n  b: |\n    x\n  c: 1\n", "a", "c"), "1")
    assertEquals(parseManyYamls("--- |\n  x\n--- y\n").map(_.size), Right(2))
    assertEquals(parseManyYamls("--- |\nx\n...\n").map(_.size), Right(1))
  }

  test("indicators and header comments") {
    assertEquals(a("a: | # comment\n  x\n"), "x\n")
    assertEquals(a("a: >- # comment\n  x\n"), "x")
    assert(isError("a: |# comment\n  x\n"))
    assert(isError("a: | x\n  y\n"))
    assert(isError("a: |0\n  x\n"))
  }

  test("CRLF and lone CR") {
    assertEquals(a("a: |\r\n  x\r\n  y\r\n"), "x\ny\n")
    assertEquals(a("a: |\r  x\r  y\r"), "x\ny\n")
    assertEquals(a("a: >\r\n  x\r\n\r\n  y\r\n"), "x\ny\n")
    assertEquals(a("a: |+\r\n  x\r\n\r\n"), "x\n\n")
    assertEquals(values("a: |\r  x\rb: 1\r"), List("x\n", "1"))
  }

  test("the end of the input") {
    assertEquals(a("a: |\n  x"), "x")
    assertEquals(a("a: >\n  x"), "x")
    assertEquals(a("a: |-\n  x"), "x")
    assertEquals(a("a: |+\n  x"), "x")
    assertEquals(a("a: |\n  x\n   "), "x\n \n")
    assertEquals(scalar("|+\n   "), "\n")
  }

  test("tabs") {
    assertEquals(a("a: |\n \tbar\n"), "\tbar\n")
    assertEquals(a("a: |\n \t\nb: 1\n"), "\t\n")
    assert(isError("a: |\n\t\nb: 1\n"))
    assert(isError("a:\n  b: |\n  \tx\n"))
  }

  test("leading empty lines indented more than the first line are an error") {
    assert(isError("a: >\n \n  \n   \n invalid\n"))
    assert(isError("a: |\n     \n  more spaces\n"))
  }

  test("unprintable characters are errors") {
    assert(isError("a: |\n  x\u0000y\n"))
    assert(isError("a: >\n  x\u0001\n"))
    assert(isError("a: |\n  \u007f\n"))
  }
}
