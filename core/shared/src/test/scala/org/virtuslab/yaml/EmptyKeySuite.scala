package org.virtuslab.yaml

import org.virtuslab.yaml.Node.{MappingNode, ScalarNode, SequenceNode}
import org.virtuslab.yaml.internal.load.parse.EventKind
import org.virtuslab.yaml.internal.load.parse.EventKind._
import org.virtuslab.yaml.internal.load.parse.{Anchor, NodeEventMetadata}

/** Empty keys: `: value` in block mappings, `{ : v }` and `[ : v ]` in flow collections. */
class EmptyKeySuite extends BaseYamlSuite {

  private def parse(text: String, comments: Boolean = false): Node =
    parseYaml(text)(ParseSettings.default.withComments(comments))
      .fold(e => fail(s"parse failed: ${e.msg}\n$text"), identity)

  private def print(node: Node): String = node.asYaml.replace(System.lineSeparator(), "\n")

  private def s(value: String): Node  = ScalarNode(value)
  private def seq(nodes: Node*): Node = SequenceNode(nodes: _*)
  private def map(es: (Node, Node)*)  = MappingNode(es: _*): Node
  private val empty: Node             = new ScalarNode("", Tag.nullTag)

  private def rejected(text: String)(implicit loc: munit.Location): Unit =
    assert(parseYaml(text).isLeft, s"accepted: $text")

  private def same(text: String)(implicit loc: munit.Location): Unit = {
    val node = parse(text, comments = true)
    assertEquals(print(node), text)
    assert(parse(print(node), comments = true).sameAs(node))
  }

  private def kinds(yaml: String): List[EventKind] =
    yaml.events.fold(e => fail(e.msg), _.toList).filter {
      case StreamStart | StreamEnd | _: DocumentStart | _: DocumentEnd => false
      case _                                                           => true
    }

  test("events of entries with an empty key") {
    assertEquals(
      kinds("a: 1\n: b\n&x : c\n:\n"),
      List[EventKind](
        MappingStart(),
        Scalar("a"),
        Scalar("1"),
        Scalar(""),
        Scalar("b"),
        Scalar("", metadata = NodeEventMetadata(Anchor("x"))),
        Scalar("c"),
        Scalar(""),
        Scalar(""),
        MappingEnd
      )
    )
    // a `:` after a complete entry starts another one
    assertEquals(
      kinds("? a\n: b\n: c\n"),
      List[EventKind](
        MappingStart(),
        Scalar("a"),
        Scalar("b"),
        Scalar(""),
        Scalar("c"),
        MappingEnd
      )
    )
  }

  test("block mappings") {
    assertEquals(parse(": a\n"), map(empty -> s("a")))
    assertEquals(parse(":"), map(empty -> empty))
    assertEquals(parse(":\n\n\n"), map(empty -> empty))
    assertEquals(
      parse("a: 1\n: 2\nb: 3\n"), {
        map(s("a") -> s("1"), empty -> s("2"), s("b") -> s("3"))
      }
    )
    assertEquals(
      parse("- :\n- : a\n  b: c\n"), {
        seq(map(empty -> empty), map(empty -> s("a"), s("b") -> s("c")))
      }
    )
    assertEquals(parse("x:\n  : y\nz: 1\n"), map(s("x") -> map(empty -> s("y")), s("z") -> s("1")))
    assertEquals(parse(": - a\n  - b\n"), map(empty -> seq(s("a"), s("b"))))
    assertEquals(parse(":\n- a\n"), map(empty -> seq(s("a"))))
    assertEquals(parse(": : a\n"), map(empty -> map(empty -> s("a"))))
    assertEquals(parse(": a: b\n"), map(empty -> map(s("a") -> s("b"))))
    assertEquals(parse("- ? : x\n"), seq(map(map(empty -> s("x")) -> empty)))
    assertEquals(parse("?\n: a\n"), map(empty -> s("a")))
    assertEquals(parse("?\n"), map(empty -> empty))
  }

  test("flow collections") {
    assertEquals(parse("{ : v }"), map(empty -> s("v")))
    assertEquals(parse("{:}"), map(empty -> empty))
    assertEquals(
      parse("{a: 1, : 2, b}"), {
        map(s("a") -> s("1"), empty -> s("2"), s("b") -> empty)
      }
    )
    assertEquals(parse("[ : v, a, : ]"), seq(map(empty -> s("v")), s("a"), map(empty -> empty)))
    assertEquals(parse("{? : v}"), map(empty -> s("v")))
  }

  test("an anchor or a tag alone is an empty key") {
    assertEquals(parse("&a : x\nb: *a\n"), map(empty -> s("x"), s("b") -> empty))
    assertEquals(parse("!!str : x\n"), map(new ScalarNode("", Tag.str) -> s("x")))
    assertEquals(parse("? &a\n: &b\n"), map(empty -> empty))
    assertEquals(parse("{&a : x}"), map(empty -> s("x")))
  }

  test("two empty keys are duplicates") {
    rejected(": a\n: b\n")
    rejected("{ : a, : b }")
    rejected("? a\n: b\n: c\n: d\n")
    assertEquals(
      parseYaml(": a\nx: y\n: b\n")(
        ParseSettings.default.withDuplicateKeys(DuplicateKeys.KeepLast)
      ),
      Right(map(empty -> s("b"), s("x") -> s("y")))
    )
    // `null` and `~` are other keys: equality is by tag and value
    assert(parseYaml(": a\nnull: b\n~: c\n").isRight)
    // the empty string is not the empty node
    assert(parseYaml(": a\n\"\": b\n").isRight)
  }

  test("decoding an empty key") {
    assertEquals(
      parse(": 1\na: 2\n").as[Map[Option[String], Int]],
      Right(Map[Option[String], Int](None -> 1, Some("a") -> 2))
    )
  }

  test("what is still an error") {
    rejected("a: : b\n")
    rejected("a: b\n : c\n")
    rejected("  : a\n: b\n")
    rejected("--- : a\n")
    rejected("a\n: b\n")
    rejected("- a\n: b\n")
    rejected("a: b: c\n")
  }

  test("the printer writes an empty key as nothing") {
    same(": a\n")
    same(":\n")
    same("a: 1\n: 2\nb:\n  : 3\n")
    same("- :\n- : a\n  b: c\n")
    same(":\n  - a\n".replace(":\n  - a\n", ":\n- a\n"))
    same("{: v}\n")
    same("{:}\n")
    same("- {a: 1, : 2}\n")
    same("&a : x\nb: *a\n")
    same("? : x\n:\n")
    val built = map(empty -> s("v"))
    assertEquals(print(built), "!!null \"\": v\n")
    assertEquals(parse(print(built)), built)
  }

  test("comments before an entry with an empty key stay before it") {
    same("# first\n: a\n")
    same("x: 1\n\n# about the entry\n: 2 # inline\n# next\ny: 3\n")
    same("- a\n# in a sequence\n- : b\n")
  }
}
