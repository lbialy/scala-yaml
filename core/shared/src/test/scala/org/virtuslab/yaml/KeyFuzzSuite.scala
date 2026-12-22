package org.virtuslab.yaml

import scala.util.Random

/**
 * Random small documents made of the pieces that keys, tags, anchors and comments are made of,
 * with a fixed seed. Whatever parses must read back equal after printing, with comments on and
 * off, and without comments printing must be stable; nothing may fail with an unexpected exception.
 */
class KeyFuzzSuite extends munit.FunSuite {

  private val pieces = Array(
    "a",
    "b",
    "'q'",
    "\"d\"",
    "12",
    "null",
    ": ",
    ":",
    "? ",
    "?",
    "- ",
    "-",
    ", ",
    "[",
    "]",
    "{",
    "}",
    "\n",
    "\n",
    "\n",
    "\n  ",
    "\n  ",
    "\n    ",
    " ",
    " ",
    "&x ",
    "*x",
    "*x ",
    "!!str ",
    "!t ",
    "! ",
    " # c",
    "\n# c\n",
    "\n  # c\n",
    "\n\n",
    "\n---\n",
    "\n...\n",
    "--- ",
    "|+\n",
    "|\n",
    ">-\n",
    "a: ",
    "b: ",
    "- a",
    "? a",
    ": b",
    "[a]",
    "{a: b}",
    "[]"
  )

  private def generate(r: Random): String = {
    val n = 1 + r.nextInt(12)
    (1 to n).map(_ => pieces(r.nextInt(pieces.length))).mkString
  }

  // the comments of a tree, without blank lines, each shared node once
  private def commentsIn(root: Node): Int = {
    val seen = new java.util.IdentityHashMap[Node, java.lang.Boolean]
    def go(n: Node): Int =
      if (seen.put(n, java.lang.Boolean.TRUE) ne null) 0
      else {
        val c = n.presentation.comments
        (c.block ++ c.inline.toList ++ c.end).count(!_.isBlankLine) + (n match {
          case m: Node.MappingNode  => m.mappings.iterator.map { case (k, v) => go(k) + go(v) }.sum
          case s: Node.SequenceNode => s.nodes.iterator.map(go).sum
          case _                    => 0
        })
      }
    go(root)
  }

  private def check(seed: Long, count: Int): Unit = {
    val r       = new Random(seed)
    var parsed  = 0
    val badness = List.newBuilder[String]
    for (_ <- 1 to count) {
      val in = generate(r)
      for (comments <- List(false, true)) {
        val settings = ParseSettings.default.withComments(comments)
        def show(what: String, more: String*) =
          badness += s"$what (comments = $comments)\n--- input\n$in\n${more.mkString("\n")}"
        parseYaml(in)(settings) match {
          case Left(e) =>
            if (e.msg.contains("Unexpected error")) show("unexpected exception", e.msg)
          case Right(node) =>
            parsed += 1
            val printed = node.asYaml
            parseYaml(printed)(settings) match {
              case Left(e) => show("printed form does not parse", "--- printed", printed, e.msg)
              case Right(again) =>
                if (again != node) show("reads back different", "--- printed", printed)
                else if (comments && commentsIn(again) != commentsIn(node))
                  show("comments are lost or repeated", "--- printed", printed)
                else if (!comments && again.asYaml != printed)
                  show("printing is not stable", "--- printed", printed, "--- again", again.asYaml)
            }
        }
      }
    }
    val bad = badness.result()
    println(s"key fuzz: $count documents, $parsed parses (comments off and on)")
    assert(parsed > count / 20, s"only $parsed of $count parsed")
    assert(
      bad.isEmpty,
      s"${bad.size} failures, the shortest:\n" + bad.sortBy(_.length).take(12).mkString("\n=====\n")
    )
  }

  test("random documents round-trip") {
    check(24L, sys.props.get("yaml-fuzz.count").map(_.toInt).getOrElse(4000))
  }
}
