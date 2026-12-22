package org.virtuslab.yaml

import org.virtuslab.yaml.Node.ScalarNode

/** A stream without documents: `parseYaml` gives an empty null node, `parseManyYamls` nothing. */
class EmptyStreamSuite extends munit.FunSuite {

  private val on = ParseSettings.default.withComments(true)

  private val empty: Either[YamlError, Node] = Right(ScalarNode("", Tag.nullTag))

  private val inputs =
    List("", " ", "\n", "\n\n  \n", "# c\n", "# c", "  # c\n\n# d\n", "...\n", "# c\n...\n")

  test("parseYaml gives an empty null node, with comments on and off") {
    inputs.foreach { in =>
      assertEquals(parseYaml(in), empty, in)
      assertEquals(parseYaml(in)(on), empty, in)
      assertEquals(in.asNode, empty, in)
    }
  }

  test("so does a document without content") {
    assertEquals(parseYaml("---\n"), empty)
    assertEquals(parseManyYamls("---\n").map(_.size), Right(1))
  }

  test("parseManyYamls gives no document") {
    inputs.foreach { in =>
      assertEquals(parseManyYamls(in), Right(Nil), in)
      assertEquals(parseManyYamls(in)(on), Right(Nil), in)
      assertEquals(decodeManyYamls[Int](in), Right(Nil), in)
    }
  }

  test("the setting for several documents does not matter") {
    List(MultipleDocuments.Error, MultipleDocuments.KeepFirst, MultipleDocuments.KeepLast).foreach {
      m => assertEquals(parseYaml("# c\n")(on.withMultipleDocuments(m)), empty)
    }
  }

  test("decoding") {
    assertEquals(decodeYaml[Option[Int]](""), Right(None))
    assertEquals(decodeYaml[Option[Int]]("# c\n"), Right(None))
    assertEquals("".as[Option[List[Int]]], Right(None))
    assert(decodeYaml[Int]("").isLeft)
    assert(decodeYaml[Map[String, Int]]("").isLeft)
  }

  test("the comments are on the node when they are kept") {
    val c = parseYaml("# c\n")(on).map(_.presentation.comments)
    assertEquals(c.map(_.block.map(_.text)), Right(List(" c")))
    assertEquals(parseYaml("# c\n").map(_.presentation.comments.isEmpty), Right(true))
  }

  test("a stream that is only directives is still an error") {
    assert(parseYaml("%YAML 1.2\n").isLeft)
  }
}
