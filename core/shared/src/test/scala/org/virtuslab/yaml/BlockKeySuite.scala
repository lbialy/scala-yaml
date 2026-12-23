package org.virtuslab.yaml

/** Plain keys of block mappings, which the scanner recognises together with their `:`. */
class BlockKeySuite extends munit.FunSuite {

  private def scalars(input: String): Either[String, List[(String, Int, Int)]] =
    parseYaml(input).left.map(_.msg).map { node =>
      def go(n: Node): List[(String, Int, Int)] = n match {
        case s: Node.ScalarNode =>
          val at = s.pos.get.start
          List((s.value, at.line, at.column))
        case s: Node.SequenceNode => s.nodes.toList.flatMap(go)
        case m: Node.MappingNode =>
          m.mappings.toList.flatMap { case (k, v) => go(k) ::: go(v) }
      }
      go(node)
    }

  private def values(input: String): Either[String, List[String]] = scalars(input).map(_.map(_._1))

  test("keys, nested keys and keys in a sequence keep their positions") {
    assertEquals(
      scalars("a: 1\nb:\n  c d: 2\n  e:\n  - f: 3\n    g: 4\n"),
      Right(
        List(
          ("a", 0, 0),
          ("1", 0, 3),
          ("b", 1, 0),
          ("c d", 2, 2),
          ("2", 2, 7),
          ("e", 3, 2),
          ("f", 4, 4),
          ("3", 4, 7),
          ("g", 5, 4),
          ("4", 5, 7)
        )
      )
    )
  }

  test("spaces before the ':' belong neither to the key nor to the value") {
    assertEquals(values("a  : 1\nb :\n  2\n"), Right(List("a", "1", "b", "2")))
  }

  test("a ':' inside a key or a value") {
    assertEquals(values("a:b: c:d\n"), Right(List("a:b", "c:d")))
    assertEquals(values("::: 1\n"), Right(List("::", "1")))
  }

  test("a second key on the line of the first one is an error") {
    assert(values("a: b: c\n").isLeft)
  }

  test("a key that takes more than one line is an error") {
    assert(values("a\nb: c\n").isLeft)
    assert(values("x: 1\na\n b: c\n").isLeft)
  }

  test("a key may have 1024 characters before its ':', not more") {
    val longest = "k" * 1024
    assertEquals(values(s"$longest: 1\n"), Right(List(longest, "1")))
    assert(values(s"k$longest: 1\n").isLeft)
  }

  test("a mapping cannot start on the line of a document start") {
    assert(values("--- a: 1\n").isLeft)
    assertEquals(values("---\na: 1\n"), Right(List("a", "1")))
  }

  test("keys with an anchor or a tag, and after an explicit key") {
    assertEquals(values("&x a: 1\n!!str b: 2\n"), Right(List("a", "1", "b", "2")))
    assertEquals(values("? a: 1\n: b: 2\n"), Right(List("a", "1", "b", "2")))
  }

  test("a key indented less than the mapping before it") {
    assert(values("  a: 1\n b: 2\n").isLeft)
    assertEquals(values("a:\n    b: 1\nc: 2\n"), Right(List("a", "b", "1", "c", "2")))
  }
}
