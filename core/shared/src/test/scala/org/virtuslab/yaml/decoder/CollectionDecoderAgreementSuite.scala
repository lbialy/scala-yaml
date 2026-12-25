package org.virtuslab.yaml.decoder

import org.virtuslab.yaml._
import org.virtuslab.yaml.Node.{MappingNode, ScalarNode, SequenceNode}

/** `forMap`, `forSeq`, `forList` and `forSet` against a copy of their first implementations: the same
  * values with the same collection types, and the same first error.
  */
class CollectionDecoderAgreementSuite extends munit.FunSuite {

  private object Old {
    def fromNodes[T](nodes: Seq[Node])(implicit c: YamlDecoder[T]): Either[ConstructError, Seq[T]] =
      nodes.map(c.construct(_)).partitionMap(identity) match {
        case (Nil, rights) => Right(rights)
        case (lefts, _)    => Left(lefts.head)
      }

    def map[K, V](node: MappingNode)(implicit
        keyDecoder: YamlDecoder[K],
        valueDecoder: YamlDecoder[V]
    ): Either[ConstructError, Map[K, V]] = {
      val decoded: Seq[Either[ConstructError, (K, V)]] = node.mappings.toSeq
        .map { case (key, value) => keyDecoder.construct(key) -> valueDecoder.construct(value) }
        .map { case (key, value) => for { k <- key; v <- value } yield (k -> v) }
      decoded.partitionMap(identity) match {
        case (lefts, _) if lefts.nonEmpty => Left(lefts.head)
        case (_, rights)                  => Right(rights.toMap)
      }
    }
  }

  private val scalars: List[Node] =
    List("1", "2", "0x1", "300", "a", "b", "true", "1.5", "", "null").map(ScalarNode(_))

  // collections of every small size, with failures in different places
  private val lists: List[List[Node]] = {
    val pool = scalars
    List(Nil) ++ pool.map(List(_)) ++ (for (a <- pool; b <- pool) yield List(a, b)) ++
      (1 to 12).map(n => List.tabulate(n)(i => ScalarNode(i.toString): Node)) ++
      (1 to 12).map(n =>
        List.tabulate(n)(i => ScalarNode(if (i % 3 == 2) "x" + i else s"$i"): Node)
      )
  }

  private def sequences: List[SequenceNode] =
    lists.flatMap { nodes =>
      List(
        SequenceNode(nodes: _*),
        new SequenceNode(nodes, Tag.seq),
        new SequenceNode(nodes.toVector, Tag.seq)
      )
    }

  private def mappings: List[MappingNode] =
    lists.flatMap { nodes =>
      List(
        MappingNode(nodes.zip(nodes.reverse): _*),
        MappingNode(nodes.map(n => n -> (ScalarNode("7"): Node)): _*),
        MappingNode(nodes.map(n => (ScalarNode("k" + nodes.indexOf(n)): Node) -> n): _*)
      )
    } :+ parsed("{1: a, 0x1: b, 01: c, 2: d, x: e}") :+ parsed("{a: 1, a: 2}")

  private def parsed(yaml: String): MappingNode =
    parseYaml(yaml)(ParseSettings.default.withDuplicateKeys(DuplicateKeys.KeepLast)) match {
      case Right(mapping: MappingNode) => mapping
      case other                       => fail(s"not a mapping: $other")
    }

  private def shape(result: Either[ConstructError, Any]): Any = result match {
    case Right(value: Iterable[_]) => (value.getClass.getName, value.toList)
    case other                     => other
  }

  private def check(actual: Either[ConstructError, Any], expected: Either[ConstructError, Any])(
      implicit loc: munit.Location
  ): Unit = assertEquals(shape(actual), shape(expected))

  test("sequences") {
    sequences.foreach { node =>
      check(YamlDecoder.forSeq[Int].construct(node), Old.fromNodes[Int](node.nodes))
      check(YamlDecoder.forSeq[Any].construct(node), Old.fromNodes[Any](node.nodes))
      check(YamlDecoder.forList[Int].construct(node), Old.fromNodes[Int](node.nodes).map(_.toList))
      check(YamlDecoder.forSet[Int].construct(node), Old.fromNodes[Int](node.nodes).map(_.toSet))
    }
  }

  test("mappings") {
    mappings.foreach { node =>
      check(YamlDecoder.forMap[Any, Any].construct(node), Old.map[Any, Any](node))
      check(YamlDecoder.forMap[String, Int].construct(node), Old.map[String, Int](node))
      check(YamlDecoder.forMap[Int, String].construct(node), Old.map[Int, String](node))
    }
  }

  test("nodes of the wrong kind") {
    val wrong = List[Node](
      ScalarNode("a"),
      ScalarNode("null"),
      new SequenceNode(Nil, Tag.nullTag),
      new MappingNode(Map.empty[Node, Node], Tag.nullTag),
      parsed("{a: 1}"),
      SequenceNode(ScalarNode("a"))
    )
    def error(name: String, node: Node) = {
      val from = if (node.tag == Tag.nullTag) s"null (${node.tag.value})" else node.tag.value
      Left(
        ConstructError.from(
          s"Could't construct $name from $from\n${node.pos.map(_.errorMsg).getOrElse("")}\n"
        )
      )
    }
    wrong.foreach { node =>
      val isSequence = node.isInstanceOf[SequenceNode] && node.tag != Tag.nullTag
      val isMapping  = node.isInstanceOf[MappingNode] && node.tag != Tag.nullTag
      if (!isSequence) {
        assertEquals(
          YamlDecoder.forSeq[Int].construct(node),
          error("scala.collection.immutable.Seq", node)
        )
        assertEquals(
          YamlDecoder.forList[Int].construct(node),
          error("scala.collection.immutable.List", node)
        )
        assertEquals(
          YamlDecoder.forSet[Int].construct(node),
          error("scala.collection.immutable.Set", node)
        )
      }
      if (!isMapping)
        assertEquals(
          YamlDecoder.forMap[Int, Int].construct(node),
          error("scala.collection.immutable.Map", node)
        )
    }
  }
}
