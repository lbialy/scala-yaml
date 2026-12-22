package org.virtuslab.yaml

import java.nio.charset.StandardCharsets
import java.nio.file.{Files, Path, Paths}
import scala.jdk.CollectionConverters._

import org.virtuslab.yaml.Node.{MappingNode, ScalarNode, SequenceNode}
import org.virtuslab.yaml.internal.load.parse.{EventKind, ParserImpl}
import org.virtuslab.yaml.internal.load.reader.Tokenizer

/**
 * Parsing with comments on must not change what is parsed: for every yaml-test-suite case the
 * parser passes (loop/ratchet.txt) and for the LinkML corpus, the nodes are equal with the
 * setting on and off, errors stay errors, and every comment the scanner found ends up on some
 * node (or is dropped only where the rules say so: aliases pass them on, and the last ones of a
 * stream that has no node to hold them).
 */
class CommentRobustnessSuite extends munit.FunSuite {

  private val on =
    ParseSettings.default.withComments(true).withDuplicateKeys(DuplicateKeys.KeepLast)
  private val off = ParseSettings.default.withDuplicateKeys(DuplicateKeys.KeepLast)

  private val repoRoot: Option[Path] =
    Iterator
      .iterate(Paths.get("").toAbsolutePath)(_.getParent)
      .takeWhile(_ != null)
      .find(p =>
        Files.exists(p.resolve("integration-tests").resolve("yaml-test-suite").resolve("VERSION"))
      )

  private def read(p: Path): String = new String(Files.readAllBytes(p), StandardCharsets.UTF_8)

  private def inputs(root: Path): List[(String, String)] = {
    val suite = root.resolve("integration-tests").resolve("yaml-test-suite")
    val passing = Files
      .readAllLines(root.resolve("loop").resolve("ratchet.txt"))
      .asScala
      .map(_.trim)
      .filter(_.nonEmpty)
      .toSet
    val dirs =
      Files.list(suite).iterator().asScala.filter(Files.isDirectory(_)).toList.flatMap { d =>
        if (Files.exists(d.resolve("in.yaml"))) List(d)
        else Files.list(d).iterator().asScala.filter(c => Files.exists(c.resolve("in.yaml"))).toList
      }
    val cases = dirs
      .map(d => suite.relativize(d).toString.replace('\\', '/') -> d)
      .filter { case (id, _) => passing.contains(id) }
      .map { case (id, d) => id -> read(d.resolve("in.yaml")) }
    val corpusDir =
      root
        .resolve("benchmark")
        .resolve("src")
        .resolve("main")
        .resolve("resources")
        .resolve("linkml")
    val corpus =
      if (!Files.isDirectory(corpusDir)) Nil
      else
        Files
          .list(corpusDir)
          .iterator()
          .asScala
          .filter(_.getFileName.toString.endsWith(".yml"))
          .map(f => s"linkml/${f.getFileName}" -> read(f))
          .toList
    (cases ++ corpus).sortBy(_._1)
  }

  // the comments of a tree, each shared node once
  private def count(roots: List[Node]): Int = {
    val seen = new java.util.IdentityHashMap[Node, java.lang.Boolean]
    def own(n: Node): Int = {
      val c = n.presentation.comments
      (c.block ++ c.inline.toList ++ c.end).count(!_.isBlankLine)
    }
    def go(n: Node): Int =
      if (seen.put(n, java.lang.Boolean.TRUE) ne null) 0
      else
        own(n) + (n match {
          case m: MappingNode  => m.mappings.iterator.map { case (k, v) => go(k) + go(v) }.sum
          case s: SequenceNode => s.nodes.iterator.map(go).sum
          case _: ScalarNode   => 0
        })
    roots.map(go).sum
  }

  test("the comment-only suite cases round-trip through parseYaml") {
    val root = repoRoot.getOrElse(fail("repository root not found"))
    val only = CommentRobustnessSuite.noNodeToHoldThem.map(_.takeWhile(_ != ':'))
    val in   = inputs(root).toMap
    only.foreach { id =>
      def parse(text: String) = parseYaml(text)(on).fold(e => fail(s"[$id] ${e.msg}"), identity)
      val node                = parse(in(id))
      assertEquals(node, ScalarNode("", Tag.nullTag): Node, id)
      assertEquals(count(List(node)), 1, id)
      val printed = node.asYaml
      val again   = parse(printed)
      assertEquals(again, node, id)
      assertEquals(count(List(again)), 1, id)
      assertEquals(again.asYaml, printed, id)
    }
  }

  test("comments on: same nodes as comments off, no comment lost (suite cases and corpus)") {
    val root = repoRoot.getOrElse(fail("repository root not found"))
    val all  = inputs(root)
    assert(all.size > 250, s"only ${all.size} inputs")
    var withComments = 0
    var lost         = List.empty[String]
    all.foreach { case (id, in) =>
      (parseManyYamls(in)(off), parseManyYamls(in)(on)) match {
        case (Right(a), Right(b)) =>
          assertEquals(b, a, s"[$id] the content changed with comments on")
          val expected = ParserImpl(Tokenizer.make(in, true), on)
            .getEvents()
            .toOption
            .get
            .count(_.kind.isInstanceOf[EventKind.Comment])
          val found = count(b)
          if (expected > 0) withComments += 1
          if (found != expected) lost ::= s"$id: ${expected - found} of $expected"
        case (Left(_), Left(_)) => ()
        case (a, b)             => fail(s"[$id] off: ${a.isRight}, on: ${b.isRight}")
      }
    }
    println(s"comments robustness: ${all.size} inputs, $withComments with comments")
    assert(withComments > 20, s"only $withComments inputs have comments")
    assertEquals(lost.sorted, CommentRobustnessSuite.noNodeToHoldThem.sorted)
  }
}

object CommentRobustnessSuite {

  /**
   * Inputs with a comment that no node holds: streams without any node (nothing to attach the
   * comment to). `parseManyYamls` returns no document for them.
   */
  val noNodeToHoldThem: List[String] = List(
    "8G76: 1 of 1", // only a comment and blank lines
    "98YD: 1 of 1", // only a comment
    "QT73: 1 of 1"  // a comment and a document end marker
  )
}
