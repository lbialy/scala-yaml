package org.virtuslab.yaml

import java.nio.charset.StandardCharsets

/**
 * Iso tests, layer 2 (PARSER.md): with comments on, `print(parse(x)) == x` byte for byte for a
 * curated corpus written in common styles (Compose files, Kubernetes manifests, CI
 * configurations, an OpenAPI document and a file of style variants), with comments and blank
 * lines; and `parse(print(parse(x)))` is `sameAs` `parse(x)`: equal including how it was written.
 *
 * The files are in `core/shared/src/test/resources/roundtrip`. Byte identity for arbitrary input
 * is not a goal: the corpus is written in the styles the printer reproduces (see
 * `FaithfulIsoSuite.notReproduced`).
 */
class FaithfulIsoSuite extends munit.FunSuite {

  private val on = ParseSettings.default.withComments(true)

  private def resource(name: String): String = {
    val in = getClass.getResourceAsStream(s"/roundtrip/$name")
    assert(in != null, s"resource roundtrip/$name not found")
    try new String(in.readAllBytes(), StandardCharsets.UTF_8)
    finally in.close()
  }

  private def parsed(text: String): List[Node] = parseManyYamls(text)(on) match {
    // a stream without documents: only parseYaml has a node for its comments
    case Right(Nil)  => List(parseYaml(text)(on).fold(e => fail(e.msg), identity))
    case Right(docs) => docs
    case Left(err)   => fail(s"parse failed: ${err.msg}")
  }

  private def printAll(docs: List[Node]): String =
    docs.map(_.asYaml).mkString.replace(System.lineSeparator(), "\n")

  // the first line that differs, with its neighbours: a failure that shows where
  private def firstDifference(expected: String, actual: String): String = {
    val e = expected.split("\n", -1)
    val a = actual.split("\n", -1)
    val i = e.zip(a).indexWhere { case (x, y) => x != y } match {
      case -1 => math.min(e.length, a.length)
      case n  => n
    }
    s"line ${i + 1}:\n  expected: ${e.lift(i).getOrElse("<end>")}\n  printed:  ${a.lift(i).getOrElse("<end>")}"
  }

  FaithfulIsoSuite.files.foreach { name =>
    test(s"print(parse($name)) is the file, byte for byte") {
      val text    = resource(name)
      val printed = printAll(parsed(text))
      assert(printed == text, s"$name differs at ${firstDifference(text, printed)}")
    }

    test(s"parse(print(parse($name))) is sameAs parse($name)") {
      val text   = resource(name)
      val first  = parsed(text)
      val second = parsed(printAll(first))
      assertEquals(second.size, first.size)
      first.zip(second).zipWithIndex.foreach { case ((a, b), i) =>
        assert(a.sameAs(b), s"$name, document $i: presentation or comments differ")
      }
    }
  }

  test("the corpus has comments, blank lines, several documents, anchors and block scalars") {
    val all = FaithfulIsoSuite.files.map(f => f -> parsed(resource(f))).toMap
    def walk(n: Node): List[Node] = n :: (n match {
      case m: Node.MappingNode  => m.mappings.toList.flatMap { case (k, v) => walk(k) ++ walk(v) }
      case s: Node.SequenceNode => s.nodes.toList.flatMap(walk)
      case _                    => Nil
    })
    val nodes = all.values.flatten.flatMap(walk).toList
    val cs    = nodes.map(_.presentation.comments)
    assert(cs.exists(_.inline.isDefined), "no inline comment")
    assert(cs.exists(_.block.exists(!_.isBlankLine)), "no block comment")
    assert(cs.exists(_.block.exists(_.isBlankLine)), "no blank line")
    assert(cs.exists(_.end.nonEmpty), "no end comment")
    assert(all("k8s-manifests.yaml").size == 4, "the Kubernetes file has four documents")
    assert(nodes.exists(_.presentation.anchor.isDefined), "no anchor")
    assert(nodes.exists(_.presentation.scalarStyle.exists(_.isInstanceOf[ScalarStyle.Block])))
    assert(nodes.exists(_.presentation.flow), "no flow collection")
    assert(nodes.exists(_.presentation.indentation.contains(0)), "no sequence at its key's column")
    assert(nodes.exists(_.presentation.indentation.contains(4)), "no four-space indentation")
  }
}

object FaithfulIsoSuite {

  val files: List[String] = List(
    "docker-compose.yaml",
    "k8s-manifests.yaml",
    "github-workflow.yaml",
    "gitlab-ci.yml",
    "openapi.yaml",
    "styles.yaml",
    "documents.yaml",
    "comments-only.yaml"
  )
}
