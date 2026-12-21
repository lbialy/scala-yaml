package org.virtuslab.yaml

import org.virtuslab.yaml.Node.{MappingNode, ScalarNode, SequenceNode}

/** Duplicate keys (bug 24) and several documents in parseYaml (bug 14), #13. */
class PolicySuite extends munit.FunSuite {

  private val keepLast  = ParseSettings.default.withDuplicateKeys(DuplicateKeys.KeepLast)
  private val keepFirst = ParseSettings.default.withMultipleDocuments(MultipleDocuments.KeepFirst)
  private val lastDoc   = ParseSettings.default.withMultipleDocuments(MultipleDocuments.KeepLast)

  private def entries(n: Node): List[(String, String)] = n match {
    case MappingNode(ms, _) =>
      ms.toList.map {
        case (ScalarNode(k, _), ScalarNode(v, _)) => (k, v); case other => fail(other.toString)
      }
    case other => fail(s"not a mapping: $other")
  }
  private def scalar(n: Node): String = n match {
    case ScalarNode(v, _) => v
    case other            => fail(other.toString)
  }

  // --- duplicate keys: the default is an error ---

  test("bug 24: a repeated key is an error by default, with the position of the second one") {
    val r = parseYaml("a: 1\nb: 2\na: 3")
    assert(r.isLeft)
    val msg = r.left.toOption.get.msg
    assert(msg.contains("Duplicate key 'a'"), msg)
    assert(msg.contains("line 2"), msg) // lines are 0-based, the second `a` is on line 2
    assert(msg.contains("DuplicateKeys.KeepLast"), msg)
  }

  test("bug 24: a repeated key is found in flow mappings, nested mappings and sequences") {
    assert(parseYaml("{a: 1, a: 2}").isLeft)
    assert(parseYaml("x:\n  a: 1\n  a: 2").isLeft)
    assert(parseYaml("- a: 1\n- b: 1\n  b: 2").isLeft)
    assert(parseYaml("[{a: 1, a: 2}]").isLeft)
    assert(parseYaml("[a: 1, a: 2]").isRight) // two one-pair mappings, not a duplicate
    assert(parseYaml("x: [1, {y: 1, y: 2}]").isLeft)
  }

  test("bug 24: keys are compared by content, not by how they are written") {
    assert(parseYaml("a: 1\n\"a\": 2").isLeft)
    assert(parseYaml("a: 1\n'a': 2").isLeft)
    assert(parseYaml("1: x\n1: y").isLeft)
    assert(parseYaml("1: x\n\"1\": y").isRight) // an int and a string
    assert(parseYaml("a: 1\nb: 1").isRight)
  }

  test("bug 24: a mapping with more than 8 keys is checked too, at any position") {
    val keys = (1 to 30).map(i => s"k$i: $i")
    assert(parseYaml(keys.mkString("\n")).isRight)
    assert(parseYaml((keys :+ "k7: again").mkString("\n")).isLeft)
    assert(parseYaml(("k7: again" +: keys).mkString("\n")).isLeft)
    assert(parseYaml((keys.take(15) ++ List("k3: again") ++ keys.drop(15)).mkString("\n")).isLeft)
  }

  test("bug 24: KeepLast keeps one entry per key, with the last value, at the first position") {
    val node = parseYaml("a: 1\nb: 2\na: 3\nc: 4\nb: 5")(keepLast).toOption.get
    assertEquals(entries(node), List("a" -> "3", "b" -> "5", "c" -> "4"))
  }

  test("bug 24: KeepLast works in nested mappings and leaves other nodes alone") {
    val node =
      parseYaml("x:\n  a: 1\n  a: 2\ny: [{b: 1, b: 2}, plain]\nz: untouched")(keepLast).toOption.get
    node match {
      case MappingNode(ms, _) =>
        val byKey = ms.toList.map {
          case (ScalarNode(k, _), v) => k -> v; case other => fail(other.toString)
        }.toMap
        assertEquals(entries(byKey("x")), List("a" -> "2"))
        byKey("y") match {
          case SequenceNode(ns, _) =>
            assertEquals(entries(ns(0)), List("b" -> "2"))
            assertEquals(scalar(ns(1)), "plain")
          case other => fail(other.toString)
        }
        assertEquals(scalar(byKey("z")), "untouched")
      case other => fail(other.toString)
    }
  }

  test("bug 24: KeepLast on a document without duplicates returns it unchanged") {
    val yaml = "a: 1\nb: [x, {c: d}]"
    val kept = parseYaml(yaml)(keepLast).toOption.get
    assertEquals(kept, parseYaml(yaml).toOption.get)
    assert(kept.sameAs(parseYaml(yaml).toOption.get))
  }

  test("bug 24: the policy applies to parseManyYamls, decodeYaml and as") {
    assert(parseManyYamls("a: 1\na: 2\n---\nb: 1")(ParseSettings.default).isLeft)
    assert(parseManyYamls("a: 1\n---\nb: 1\nb: 2").isLeft)
    val many = parseManyYamls("a: 1\na: 2\n---\nb: 1\nb: 2")(keepLast).toOption.get
    assertEquals(many.map(entries), List(List("a" -> "2"), List("b" -> "2")))
    assert("a: 1\na: 2".as[Map[String, Int]].isLeft)
    assertEquals(
      "a: 1\na: 2".as[Map[String, Int]](implicitly, LoadSettings.empty, keepLast),
      Right(Map("a" -> 2))
    )
    assertEquals(
      decodeYaml[Map[String, Int]]("a: 1\na: 2")(implicitly, LoadSettings.empty, keepLast),
      Right(Map("a" -> 2))
    )
    assertEquals(
      decodeManyYamls[Map[String, Int]]("a: 1\na: 2\n---\nb: 3")(
        implicitly,
        LoadSettings.empty,
        keepLast
      ),
      Right(List(Map("a" -> 2), Map("b" -> 3)))
    )
  }

  test("bug 24: detection is linear (large mappings, and nodes shared through aliases)") {
    val n   = 60000
    val big = (1 to n).map(i => s"key$i: $i").mkString("\n")
    val t0  = System.nanoTime()
    assert(parseYaml(big).isRight)
    assert(parseYaml(big + "\nkey" + (n / 2) + ": dup").isLeft)
    assert(parseYaml(big)(keepLast).isRight)
    // 40 levels, each referring to the previous twice: 2^40 paths through the tree, 40 nodes
    val dag =
      ("l0: &l0 [x, x]" +: (1 to 40).map(i => s"l$i: &l$i [*l${i - 1}, *l${i - 1}]")).mkString("\n")
    val manyAliases = ParseSettings.default.withMaxAliasesForCollections(100)
    assert(parseYaml(dag)(manyAliases).isRight)
    assert(parseYaml(dag)(manyAliases.withDuplicateKeys(DuplicateKeys.KeepLast)).isRight)
    val ms = (System.nanoTime() - t0) / 1000000
    assert(ms < 20000, s"took $ms ms")
  }

  test("bug 24: no false positive for equal values or equal keys in different mappings") {
    assert(parseYaml("a: 1\nb: 1\nc: 1").isRight)
    assert(parseYaml("x: {a: 1}\ny: {a: 1}").isRight)
    assert(parseYaml("- {a: 1}\n- {a: 1}").isRight)
    assert(parseYaml("a: &r {k: 1}\nb: *r\nc: *r").isRight)
  }

  // --- several documents ---

  test("bug 14: parseYaml with several documents is an error that points to parseManyYamls") {
    val r = parseYaml("a\n---\nb")
    assert(r.isLeft)
    val msg = r.left.toOption.get.msg
    assert(msg.contains("parseManyYamls"), msg)
    assert(msg.contains("MultipleDocuments"), msg)
    assert(parseYaml("---\na\n---\nb\n").isLeft)
    assert(parseYaml("a\n...\n---\nb\n...\n").isLeft)
    assert(parseYaml("---\n---\n").isLeft)
  }

  test("bug 14: KeepFirst and KeepLast pick a document") {
    assertEquals(scalar(parseYaml("a\n---\nb\n---\nc")(keepFirst).toOption.get), "a")
    assertEquals(scalar(parseYaml("a\n---\nb\n---\nc")(lastDoc).toOption.get), "c")
    assertEquals(entries(parseYaml("x: 1\n---\ny: 2")(keepFirst).toOption.get), List("x" -> "1"))
    assertEquals(entries(parseYaml("x: 1\n---\ny: 2")(lastDoc).toOption.get), List("y" -> "2"))
  }

  test("bug 14: one document is unaffected by the option, and so is parseManyYamls") {
    for (s <- List(ParseSettings.default, keepFirst, lastDoc)) {
      assertEquals(scalar(parseYaml("a")(s).toOption.get), "a")
      assertEquals(scalar(parseYaml("---\na\n...\n")(s).toOption.get), "a")
      assertEquals(parseManyYamls("a\n---\nb")(s).toOption.map(_.map(scalar)), Some(List("a", "b")))
    }
    assertEquals(parseManyYamls("a\n---\nb").toOption.map(_.map(scalar)), Some(List("a", "b")))
  }

  test("bug 14: decodeYaml and as follow the option") {
    assert("a\n---\nb".as[String].isLeft)
    assertEquals("a\n---\nb".as[String](implicitly, LoadSettings.empty, keepFirst), Right("a"))
    assertEquals("a\n---\nb".as[String](implicitly, LoadSettings.empty, lastDoc), Right("b"))
    assertEquals(
      decodeYaml[String]("a\n---\nb")(implicitly, LoadSettings.empty, lastDoc),
      Right("b")
    )
    assertEquals("a\n---\nb".asMany[String], Right(List("a", "b")))
  }

  test("bug 14: an implicit ParseSettings in scope is used") {
    implicit val settings: ParseSettings = keepFirst
    assertEquals(scalar(parseYaml("a\n---\nb").toOption.get), "a")
    assertEquals("a\n---\nb".as[String], Right("a"))
  }

  // --- the settings themselves ---

  test("ParseSettings: defaults, withX and equality") {
    assertEquals(ParseSettings.default.duplicateKeys, DuplicateKeys.Error)
    assertEquals(ParseSettings.default.multipleDocuments, MultipleDocuments.Error)
    assertEquals(keepLast.duplicateKeys, DuplicateKeys.KeepLast)
    assertEquals(keepLast.multipleDocuments, MultipleDocuments.Error)
    assertEquals(lastDoc.multipleDocuments, MultipleDocuments.KeepLast)
    assertEquals(lastDoc.duplicateKeys, DuplicateKeys.Error)
    assertNotEquals(keepLast, ParseSettings.default)
    assertNotEquals(keepFirst, lastDoc)
    assertEquals(
      ParseSettings.default.withDuplicateKeys(DuplicateKeys.KeepLast).withMaxNestingDepth(7),
      ParseSettings.default.withMaxNestingDepth(7).withDuplicateKeys(DuplicateKeys.KeepLast)
    )
    assertEquals(
      ParseSettings.default.withDuplicateKeys(DuplicateKeys.Error),
      ParseSettings.default
    )
  }
}
