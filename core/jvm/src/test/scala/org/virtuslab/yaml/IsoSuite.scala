package org.virtuslab.yaml

import java.nio.charset.StandardCharsets
import java.nio.file.{Files, Path, Paths}
import scala.jdk.CollectionConverters._

/**
 * Semantic iso test, layer 1 of PARSER.md ("Iso tests"): `parse(print(parse(x))) == parse(x)`,
 * with the content-only equality of `Node`. Inputs: every valid yaml-test-suite case that
 * the parser passes (loop/ratchet.txt), and the LinkML corpus of the benchmarks. A failure is a printer or a
 * parser bug; known ones are listed in [[IsoSuite.knownExceptions]] with the reason.
 *
 * JVM only: the inputs are files of the repository (found from the working directory upwards).
 */
class IsoSuite extends munit.FunSuite {

  private val repoRoot: Option[Path] =
    Iterator
      .iterate(Paths.get("").toAbsolutePath)(_.getParent)
      .takeWhile(_ != null)
      .find(p =>
        Files.exists(p.resolve("integration-tests").resolve("yaml-test-suite").resolve("VERSION"))
      )

  private def read(p: Path): String = new String(Files.readAllBytes(p), StandardCharsets.UTF_8)

  private def suiteCases(root: Path): List[(String, String)] = {
    val suite = root.resolve("integration-tests").resolve("yaml-test-suite")
    val dirs =
      Files.list(suite).iterator().asScala.filter(Files.isDirectory(_)).toList.flatMap { d =>
        if (Files.exists(d.resolve("in.yaml"))) List(d)
        else Files.list(d).iterator().asScala.filter(c => Files.exists(c.resolve("in.yaml"))).toList
      }
    // The cases the parser passes (loop/ratchet.txt, kept up to date by the suite spec): for the
    // others the parser itself is wrong, and a round trip proves nothing.
    val passing = Files
      .readAllLines(root.resolve("loop").resolve("ratchet.txt"))
      .asScala
      .map(_.trim)
      .filter(_.nonEmpty)
      .toSet
    dirs
      .filterNot(d => Files.exists(d.resolve("error"))) // only valid documents
      .filter(d => passing.contains(suite.relativize(d).toString.replace('\\', '/')))
      .map(d => suite.relativize(d).toString.replace('\\', '/') -> read(d.resolve("in.yaml")))
      .sortBy(_._1)
  }

  private def corpus(root: Path): List[(String, String)] = {
    val dir = root
      .resolve("benchmark")
      .resolve("src")
      .resolve("main")
      .resolve("resources")
      .resolve("linkml")
    if (!Files.isDirectory(dir)) Nil
    else
      Files
        .list(dir)
        .iterator()
        .asScala
        .filter(_.getFileName.toString.endsWith(".yml"))
        .map(f => s"linkml/${f.getFileName}" -> read(f))
        .toList
        .sortBy(_._1)
  }

  /** None when the case is not a valid round trip subject (the parser does not read it). */
  private def roundTrip(input: String): Option[Either[String, Unit]] =
    parseManyYamls(input)(ParseSettings.default.withDuplicateKeys(DuplicateKeys.KeepLast)) match {
      case Left(_) => None
      case Right(nodes) =>
        Some(
          nodes.zipWithIndex.foldLeft[Either[String, Unit]](Right(())) {
            case (Left(e), _) => Left(e)
            case (Right(_), (n, i)) =>
              val printed = n.asYaml
              parseYaml(printed)(
                ParseSettings.default.withDuplicateKeys(DuplicateKeys.KeepLast)
              ) match {
                case Left(err) =>
                  Left(s"document $i: the printed form does not parse: ${err.msg}\n$printed")
                case Right(again) =>
                  if (again == n) Right(())
                  else
                    Left(
                      s"document $i: parse(print(parse(x))) differs from parse(x)\nprinted:\n$printed"
                    )
              }
          }
        )
    }

  test("iso: yaml-test-suite valid cases that parse") {
    val root = repoRoot.getOrElse(
      fail("integration-tests/yaml-test-suite not found above the working directory")
    )
    val cases = suiteCases(root)
    assert(cases.size > 250, s"only ${cases.size} cases found")
    val results  = cases.map { case (id, in) => (id, roundTrip(in)) }
    val checked  = results.collect { case (id, Some(r)) => id -> r }
    val failures = checked.collect { case (id, Left(msg)) => id -> msg }.toMap

    val unexpected = failures.filterNot { case (id, _) => IsoSuite.knownExceptions.contains(id) }
    val fixed      = IsoSuite.knownExceptions.keySet.filterNot(id => failures.contains(id))
    println(
      s"iso (suite): ${cases.size} valid cases, ${checked.size} parsed, " +
        s"${checked.size - failures.size} round-trip, ${failures.size} known exceptions"
    )
    assert(
      unexpected.isEmpty,
      unexpected.toList.sortBy(_._1).map { case (id, m) => s"[$id] $m" }.mkString("\n---\n")
    )
    assert(
      fixed.isEmpty,
      s"these known exceptions now round-trip, remove them from IsoSuite.knownExceptions: ${fixed.toList.sorted
          .mkString(" ")}"
    )
    assert(
      checked.size == cases.size,
      s"${cases.size - checked.size} passing cases do not parse in the iso test"
    )
  }

  // without the source style nulls are written as `!!null`, however they were spelled
  private def sameNulls(node: Node): Node = node match {
    case n: Node.ScalarNode if n.tag == Tag.nullTag => Node.ScalarNode("", Tag.nullTag)
    case n: Node.ScalarNode                         => n
    case n: Node.SequenceNode => Node.SequenceNode(n.nodes.map(sameNulls), n.tag)
    case n: Node.MappingNode  =>
      // through a sequence of pairs, so that the tag stays
      Node.SequenceNode(
        n.mappings.toList.map { case (k, v) =>
          Node.SequenceNode(sameNulls(k), sameNulls(v)): Node
        },
        n.tag
      )
  }

  test("iso with the source style off: yaml-test-suite and the LinkML corpus") {
    val root     = repoRoot.getOrElse(fail("repository root not found"))
    val off      = PrintSettings.default.withSourceStyle(false)
    val settings = ParseSettings.default.withDuplicateKeys(DuplicateKeys.KeepLast)
    val failures = (suiteCases(root) ++ corpus(root)).flatMap { case (id, in) =>
      parseManyYamls(in)(settings).fold(e => fail(s"[$id] ${e.msg}"), identity).flatMap { n =>
        val printed = n.asYaml(off)
        parseYaml(printed)(settings) match {
          case Left(err) => Some(s"[$id] does not parse: ${err.msg}\n$printed")
          case Right(again) if sameNulls(again) != sameNulls(n) =>
            Some(s"[$id] reads back different:\n$printed")
          case _ => None
        }
      }
    }
    assert(failures.isEmpty, failures.map(_.take(600)).mkString("\n---\n"))
  }

  test("iso: the LinkML corpus of the benchmarks") {
    val root  = repoRoot.getOrElse(fail("repository root not found"))
    val files = corpus(root)
    assert(files.nonEmpty, "no corpus files found")
    files.foreach { case (name, in) =>
      roundTrip(in) match {
        case Some(Right(())) => ()
        case Some(Left(msg)) => fail(s"$name: $msg".take(2000))
        case None            => fail(s"$name does not parse")
      }
    }
  }

  test("iso: the runner itself detects a printer that changes content") {
    // a document that round trips, and a hand-made pair that must not compare equal
    assertEquals(roundTrip("a: [1, 2]\n"), Some(Right(())))
    assertEquals(roundTrip("a: [1\n"), None)
    assertNotEquals(parseYaml("a: 1").toOption.get, parseYaml("a: 2").toOption.get)
  }
}

object IsoSuite {

  /**
   * Valid suite cases that the parser reads but that do not round trip, with the reason. Each is a
   * known bug or out of scope; the test fails when one of them starts to round trip (remove it
   * here) or when another case fails.
   */
  val knownExceptions: Map[String, String] = Map.empty
}
