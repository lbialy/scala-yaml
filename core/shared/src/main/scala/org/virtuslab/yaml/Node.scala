package org.virtuslab.yaml

import scala.collection.immutable.VectorMap

import org.virtuslab.yaml.Range
import org.virtuslab.yaml.Tag
import org.virtuslab.yaml.syntax.NodeSelector
import org.virtuslab.yaml.syntax.YamlPrimitive

/**
  * ADT that corresponds to the YAML representation graph nodes https://yaml.org/spec/1.2/spec.html#id2764044
*/
sealed trait Node {
  def pos: Option[Range]
  def tag: Tag

  /** How the node was written in the source; [[Presentation.empty]] for nodes built in code. */
  def presentation: Presentation

  /**
   * Whether `other` is the same content written the same way: the content of `equals` (tag,
   * value, children) and, for this node and every node below it, the same [[Presentation]] and
   * the same order of mapping entries. Positions are never compared.
   */
  def sameAs(other: Node): Boolean = Node.sameAs(this, other)
  def as[T](implicit
      c: YamlDecoder[T],
      settings: LoadSettings = LoadSettings.empty
  ): Either[YamlError, T] =
    c.construct(this)

  def modify(index: Int): NodeVisitor = NodeVisitor(this, List(NodeSelector.IntSelector(index)))
  def modify(field: String): NodeVisitor =
    NodeVisitor(this, List(NodeSelector.StringSelector(field)))
}

object Node {

  /**
   * `equals` and `hashCode` of the three node classes compare content only (tag, value and
   * children): positions and presentation are ignored, so a node built in code equals the same
   * content parsed from `a`, `'a'` or `"a"`, and can be used to look it up in a mapping.
   */
  final case class ScalarNode private[yaml] (
      value: String,
      tag: Tag,
      pos: Option[Range] = None,
      presentation: Presentation = Presentation.empty
  ) extends Node {
    override def equals(other: Any): Boolean = other match {
      case that: ScalarNode => (this eq that) || (value == that.value && tag == that.tag)
      case _                => false
    }
    override def hashCode: Int = 31 * value.hashCode + tag.hashCode
  }

  object ScalarNode {
    def apply(value: String): ScalarNode = new ScalarNode(value, Tag.resolveTag(value))
    def unapply(node: ScalarNode): Option[(String, Tag)] = Some((node.value, node.tag))
  }

  final case class SequenceNode private[yaml] (
      nodes: Seq[Node],
      tag: Tag,
      pos: Option[Range] = None,
      presentation: Presentation = Presentation.empty
  ) extends Node {
    override def equals(other: Any): Boolean = other match {
      case that: SequenceNode => (this eq that) || (tag == that.tag && nodes == that.nodes)
      case _                  => false
    }
    override def hashCode: Int = 31 * nodes.hashCode + tag.hashCode
  }
  object SequenceNode {
    def apply(nodes: Node*): SequenceNode = new SequenceNode(nodes, Tag.seq, None)
    def apply(first: YamlPrimitive, rest: YamlPrimitive*): SequenceNode = {
      val nodes: List[YamlPrimitive] = (first :: rest.toList)
      new SequenceNode(nodes.map(_.node), Tag.seq, None)
    }
    def unapply(node: SequenceNode): Option[(Seq[Node], Tag)] = Some((node.nodes, node.tag))
  }

  final case class MappingNode private[yaml] (
      mappings: Map[Node, Node],
      tag: Tag,
      pos: Option[Range] = None,
      presentation: Presentation = Presentation.empty
  ) extends Node {
    override def equals(other: Any): Boolean = other match {
      case that: MappingNode => (this eq that) || (tag == that.tag && mappings == that.mappings)
      case _                 => false
    }
    override def hashCode: Int = 31 * mappings.hashCode + tag.hashCode
  }
  object MappingNode {
    def apply(mappings: Map[Node, Node]): MappingNode = MappingNode(mappings, Tag.map, None)
    def apply(mappings: (Node, Node)*): MappingNode =
      MappingNode(VectorMap.from(mappings), Tag.map, None)
    def apply(
        first: (YamlPrimitive, YamlPrimitive),
        rest: (YamlPrimitive, YamlPrimitive)*
    ): MappingNode = {
      val primitives = (first :: rest.toList)
      val mappings   = VectorMap.from(primitives.map { case (k, v) => (k.node -> v.node) })
      new MappingNode(mappings, Tag.map, None)
    }
    def unapply(node: MappingNode): Option[(Map[Node, Node], Tag)] = Some((node.mappings, node.tag))
  }

  private def sameAs(a: Node, b: Node): Boolean =
    (a eq b) || ((a, b) match {
      case (x: ScalarNode, y: ScalarNode) => x == y && x.presentation == y.presentation
      case (x: SequenceNode, y: SequenceNode) =>
        x.tag == y.tag && x.presentation == y.presentation && x.nodes.size == y.nodes.size &&
        x.nodes.iterator.zip(y.nodes.iterator).forall { case (p, q) => sameAs(p, q) }
      case (x: MappingNode, y: MappingNode) =>
        x.tag == y.tag && x.presentation == y.presentation && x.mappings.size == y.mappings.size &&
        x.mappings.iterator.zip(y.mappings.iterator).forall { case ((k1, v1), (k2, v2)) =>
          sameAs(k1, k2) && sameAs(v1, v2)
        }
      case _ => false
    })

  implicit class ModifyOps(val either: Either[ModifyError, Node]) extends AnyVal {
    def modify(index: Int): Either[ModifyError, NodeVisitor]    = either.map(_.modify(index))
    def modify(field: String): Either[ModifyError, NodeVisitor] = either.map(_.modify(field))
  }

}
