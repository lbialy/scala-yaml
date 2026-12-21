package org.virtuslab.yaml

import scala.collection.immutable.VectorMap

import org.virtuslab.yaml.Node.{MappingNode, ScalarNode}

case class SixFields(zeta: Int, alpha: String, mid: Boolean, beta: Int, omega: String, gamma: Int)
object SixFields {
  implicit val codec: YamlCodec[SixFields] = YamlCodec.derive[SixFields]
}

sealed trait Shape
case class Wide(zz: Int, aa: Int, mm: Int, bb: Int, yy: Int, cc: Int) extends Shape
object Shape {
  implicit val codec: YamlCodec[Shape] = YamlCodec.derive[Shape]
}

/** Mappings keep insertion order wherever they are built (#11). */
class OrderedMappingSuite extends munit.FunSuite {

  private def keys(node: Node): List[String] = node match {
    case MappingNode(ms, _) => ms.keys.toList.collect { case ScalarNode(k, _) => k }
    case other              => fail(s"not a mapping: $other")
  }

  private val names = List("zeta", "alpha", "mid", "beta", "omega", "gamma", "delta", "kappa", "b")

  test("a parsed mapping keeps the order of its keys, in block and flow style") {
    val block = names.map(k => s"$k: 1").mkString("\n")
    assertEquals(keys(parseYaml(block).toOption.get), names)
    val flow = names.map(k => s"$k: 1").mkString("{", ", ", "}")
    assertEquals(keys(parseYaml(flow).toOption.get), names)
  }

  private def parsedMap(n: Int): Map[Node, Node] =
    parseYaml((1 to n).map(i => s"k${n - i}: v$i").mkString("\n")).toOption.get match {
      case MappingNode(ms, _) => ms
      case other              => fail(other.toString)
    }

  test("a parsed mapping answers lookups, small and large") {
    for (n <- List(0, 1, 2, 8, 9, 20, 300)) {
      val ms = if (n == 0) Map.empty[Node, Node] else parsedMap(n)
      assertEquals(ms.size, n)
      assertEquals(ms.isEmpty, n == 0)
      for ((k, v) <- ms.toList) {
        assertEquals(ms.get(k), Some(v))
        assert(ms.contains(k))
      }
      assertEquals(ms.get(ScalarNode("absent")), None)
      assert(!ms.contains(ScalarNode("absent")))
      assertEquals(ms.keys.size, n)
      assertEquals(ms.values.size, n)
    }
  }

  test("operations on a parsed mapping keep the order") {
    val ms    = parsedMap(12)
    val keys  = ms.keys.toList
    val first = keys.head
    assertEquals(ms.updated(first, ScalarNode("x")).keys.toList, keys)
    assertEquals(
      ms.updated(ScalarNode("new"), ScalarNode("x")).keys.toList,
      keys :+ ScalarNode("new")
    )
    assertEquals(ms.removed(first).keys.toList, keys.tail)
    assertEquals(ms.filter { case (k, _) => k != first }.keys.toList, keys.tail)
    assertEquals(ms.map { case (k, v) => (k, v) }.keys.toList, keys)
    assertEquals(
      (ms ++ Map(ScalarNode("z") -> ScalarNode("1"))).keys.toList,
      keys :+ ScalarNode("z")
    )
    assertEquals(ms.toList.map(_._1), keys)
  }

  test("a parsed mapping equals a map with the same entries, and hashes alike") {
    val ms    = parsedMap(12)
    val other = VectorMap.from(ms.toList.reverse)
    assertEquals(ms, other)
    assertEquals(other, ms)
    assertEquals(ms.hashCode, other.hashCode)
    assertEquals(ms.toMap, ms)
  }

  test("MappingNode.apply keeps the order of its pairs (Node pairs)") {
    val pairs = names.map(k => (ScalarNode(k): Node) -> (ScalarNode("v"): Node))
    assertEquals(keys(MappingNode(pairs*)), names)
  }

  test("lookups on an ordered mapping find every key it holds") {
    val node = parseYaml(names.map(k => s"$k: $k").mkString("\n")).toOption.get
    node match {
      case MappingNode(ms, _) =>
        assertEquals(ms.size, names.size)
        for ((k, v) <- ms.toList) assertEquals(ms.get(k), Some(v))
      case _ => fail("not a mapping")
    }
  }

  test("a case class with more than four fields prints its fields in declaration order") {
    val yaml = SixFields(1, "a", true, 2, "o", 3).asYaml
    assertEquals(
      yaml.linesIterator.map(_.takeWhile(_ != ':')).toList,
      List("zeta", "alpha", "mid", "beta", "omega", "gamma")
    )
  }

  test("a case class round-trips through yaml with its field order") {
    val value = SixFields(1, "a", true, 2, "o", 3)
    assertEquals(value.asYaml.as[SixFields], Right(value))
  }

  test("an ADT member with many fields keeps its order, behind a discriminator or wrapper") {
    val yaml = (Wide(1, 2, 3, 4, 5, 6): Shape).asYaml
    val ks = yaml.linesIterator
      .filter(l => l.nonEmpty && !l.startsWith(" "))
      .map(_.takeWhile(_ != ':'))
      .toList
    assert(ks.nonEmpty)
    val fields = yaml.linesIterator
      .map(_.trim.takeWhile(_ != ':'))
      .filter(Set("zz", "aa", "mm", "bb", "yy", "cc"))
      .toList
    assertEquals(fields, List("zz", "aa", "mm", "bb", "yy", "cc"))
  }

  test("a Map encoder keeps the iteration order of the map it is given") {
    val m: Map[String, Int] =
      scala.collection.immutable.ListMap("z" -> 1, "a" -> 2, "m" -> 3, "b" -> 4, "q" -> 5, "c" -> 6)
    assertEquals(
      keys(implicitly[YamlEncoder[Map[String, Int]]].asNode(m)),
      List("z", "a", "m", "b", "q", "c")
    )
  }

  test("modifying a value keeps the position of its key") {
    val node    = parseYaml("z: 1\na: 2\nm: 3\nb: 4\nq: 5\nc: 6").toOption.get
    val updated = node.modify("a").setValue("9").toOption.get
    assertEquals(keys(updated), List("z", "a", "m", "b", "q", "c"))
    assertEquals(
      keys(updated.modify("m").removeValue().toOption.get),
      List("z", "a", "b", "q", "c")
    )
  }
}
