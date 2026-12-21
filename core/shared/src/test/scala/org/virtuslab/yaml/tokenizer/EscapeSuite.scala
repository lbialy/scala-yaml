package org.virtuslab.yaml
package tokenizer

import org.virtuslab.yaml.Node.MappingNode
import org.virtuslab.yaml.Node.ScalarNode

/** Escape sequences of double-quoted scalars and the folding bugs of group E1. */
class EscapeSuite extends BaseYamlSuite {

  private def scalar(yaml: String): String = parseYaml(yaml) match {
    case Right(ScalarNode(v, _)) => v
    case other                   => fail(s"not a scalar: $other")
  }

  private def a(yaml: String): String = parseYaml(yaml) match {
    case Right(MappingNode(m, _)) =>
      m.values.head match {
        case ScalarNode(v, _) => v
        case other            => fail(s"not a scalar: $other")
      }
    case other => fail(s"not a mapping: $other")
  }

  private def isError(yaml: String): Boolean = parseYaml(yaml).isLeft

  private def dq(escaped: String): String = scalar("\"" + escaped + "\"")

  test("every single-character escape of YAML 1.2") {
    assertEquals(dq("\\0"), "\u0000")
    assertEquals(dq("\\a"), "\u0007")
    assertEquals(dq("\\b"), "\b")
    assertEquals(dq("\\t"), "\t")
    assertEquals(dq("\\\t"), "\t")
    assertEquals(dq("\\n"), "\n")
    assertEquals(dq("\\v"), "\u000b")
    assertEquals(dq("\\f"), "\f")
    assertEquals(dq("\\r"), "\r")
    assertEquals(dq("\\e"), "\u001b")
    assertEquals(dq("\\ "), " ")
    assertEquals(dq("\\\""), "\"")
    assertEquals(dq("\\/"), "/")
    assertEquals(dq("\\\\"), "\\")
    assertEquals(dq("\\N"), "\u0085")
    assertEquals(dq("\\_"), "\u00a0")
    assertEquals(dq("\\L"), "\u2028")
    assertEquals(dq("\\P"), "\u2029")
  }

  // bug Q1
  test("hexadecimal escapes") {
    assertEquals(a("a: \"\\x41\""), "A")
    assertEquals(dq("\\x0d\\x0a"), "\r\n")
    assertEquals(dq("\\xe9"), "\u00e9")
    assertEquals(dq("\\xFF"), "\u00ff")
    assertEquals(dq("\\u00e9"), "\u00e9")
    assertEquals(dq("\\u263A"), "\u263a")
    assertEquals(dq("\\U0001F600"), "\ud83d\ude00")
    assertEquals(dq("\\U0010FFFF"), "\udbff\udfff")
    assertEquals(dq("\\U00000041"), "A")
    assertEquals(dq("\\ud83d\\ude00"), "\ud83d\ude00")
  }

  // bug Q1
  test("an unknown escape or a malformed hexadecimal escape is an error") {
    assert(isError("a: \"\\q\""))
    assert(isError("\"\\1\""))
    assert(isError("\"\\x4\""))
    assert(isError("\"\\x4G\""))
    assert(isError("\"\\u12\""))
    assert(isError("\"\\uZZZZ\""))
    assert(isError("\"\\U0000004\""))
    assert(isError("\"\\U00110000\""))
    assert(isError("\"\\U0000D800\""))
    assert(isError("\"a\\"))
    assert(isError("\"\\"))
  }

  test("escapes in keys and in flow collections") {
    val Right(MappingNode(m, _)) = parseYaml("\"\\x41\": b"): @unchecked
    assertEquals(m.keys.collect { case ScalarNode(v, _) => v }.toList, List("A"))
    val Right(Node.SequenceNode(nodes, _)) = parseYaml("[\"\\x41\", \"\\u00e9\"]"): @unchecked
    assertEquals(nodes.collect { case ScalarNode(v, _) => v }, List("A", "\u00e9"))
  }

  test("single-quoted scalars have no escapes") {
    assertEquals(scalar("'\\x41'"), "\\x41")
    assertEquals(scalar("'it''s'"), "it's")
    assertEquals(scalar("'\\'"), "\\")
  }

  test("an escape does not start a comment or end the scalar early") {
    assertEquals(dq("a \\\" b"), "a \" b")
    assertEquals(dq("\\\\"), "\\")
    assertEquals(dq("#\\x23"), "##")
  }

  // bug 10
  test("trailing white space of a plain line is dropped when it is folded") {
    assertEquals(a("a: x  \n  y"), "x y")
    assertEquals(a("a: x \t \n  y"), "x y")
    assertEquals(a("a: x  \n\n  y"), "x\ny")
  }

  // bug Q2
  test("an escaped break followed by an empty line yields a line feed") {
    assertEquals(a("a: \"x\\\n\n  y\""), "x\ny")
    assertEquals(a("a: \"x\\\n\n\n  y\""), "x\n\ny")
  }

  // bug Q3
  test("trailing white space before a break in a quoted scalar is dropped") {
    assertEquals(a("a: \"x   \n  y\""), "x y")
    assertEquals(a("a: 'x   \n  y'"), "x y")
    assertEquals(a("a: \"x \t \n  y\""), "x y")
    assertEquals(a("a: \"x\\  \n  y\""), "x  y") // an escaped space is kept
  }

  test("tabs inside folded lines") {
    assertEquals(a("a: \"x\n \ty\""), "x y")
    assertEquals(a("a: \"x\t\n y\""), "x y")
    assertEquals(a("a: \"x \t y\""), "x \t y")
  }

  test("escaped CR LF in a quoted scalar") {
    assertEquals(scalar("\"a\\\r\n  b\""), "ab")
    assertEquals(scalar("\"a \\\r\n  b\""), "a b")
    assertEquals(scalar("\"a\r\n\r\nb\""), "a\nb")
  }
}
