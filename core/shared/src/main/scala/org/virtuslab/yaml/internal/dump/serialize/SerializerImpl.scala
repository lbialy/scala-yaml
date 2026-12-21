package org.virtuslab.yaml.internal.dump.serialize

import scala.collection.mutable.Builder
import org.virtuslab.yaml.CustomTag
import org.virtuslab.yaml.Node
import org.virtuslab.yaml.Tag
import org.virtuslab.yaml.internal.load.parse.Anchor
import org.virtuslab.yaml.internal.load.parse.EventKind
import org.virtuslab.yaml.internal.load.parse.EventKind._
import org.virtuslab.yaml.internal.load.parse.NodeEventMetadata

import scala.collection.immutable.ArraySeq

object SerializerImpl extends Serializer {
  override def toEvents(node: Node): Seq[EventKind] = {
    val builder = ArraySeq.newBuilder[EventKind]
    builder.addOne(DocumentStart)
    convertNode(node, builder, new Anchors)
    builder.addOne(DocumentEnd).result()
  }

  /**
   * The anchored nodes written so far, by identity: a node with an anchor name in its
   * presentation is written with `&name` the first time and as the alias `*name` whenever the
   * very same object comes again. Allocated only when a document has anchors.
   */
  private final class Anchors {
    private var written: java.util.IdentityHashMap[Node, java.lang.Boolean] = null

    /** The anchor to write the node with, and whether the node was written before. */
    def anchorOf(node: Node): String = node.presentation.anchor match {
      case Some(name) => name
      case None       => null
    }

    def alreadyWritten(node: Node): Boolean = {
      if (written eq null) written = new java.util.IdentityHashMap
      written.put(node, java.lang.Boolean.TRUE) ne null
    }
  }

  private def convertNode(
      node: Node,
      builder: Builder[EventKind, Seq[EventKind]],
      anchors: Anchors
  ): Unit = {
    val name = anchors.anchorOf(node)
    if ((name ne null) && anchors.alreadyWritten(node)) builder.addOne(new Alias(Anchor(name)))
    else {
      val anchor = if (name eq null) None else Some(Anchor(name))
      // a tag that was written in the source and is not one of the core schema is kept
      def collectionMetadata(tag: Tag): NodeEventMetadata =
        new NodeEventMetadata(
          anchor = anchor,
          tag = if (tag.isInstanceOf[CustomTag]) Some(tag) else None
        )
      def hasProps(tag: Tag): Boolean = anchor.isDefined || tag.isInstanceOf[CustomTag]
      builder.addOne(node match {
        case scalar: Node.ScalarNode =>
          new Scalar(
            scalar.value,
            metadata = new NodeEventMetadata(anchor = anchor, tag = new Some(scalar.tag))
          )
        case mapping: Node.MappingNode =>
          builder.addOne(
            if (!hasProps(mapping.tag)) MappingStart
            else new MappingStart(collectionMetadata(mapping.tag))
          )
          val it = mapping.mappings.iterator
          while (it.hasNext) {
            val kv = it.next()
            convertNode(kv._1, builder, anchors)
            convertNode(kv._2, builder, anchors)
          }
          MappingEnd
        case sequence: Node.SequenceNode =>
          builder.addOne(
            if (!hasProps(sequence.tag)) SequenceStart
            else new SequenceStart(collectionMetadata(sequence.tag))
          )
          val it = sequence.nodes.iterator
          while (it.hasNext) convertNode(it.next(), builder, anchors)
          SequenceEnd
      })
    }
  }

  private val MappingStart  = new MappingStart()
  private val SequenceStart = new SequenceStart()
  private val DocumentStart = new DocumentStart()
  private val DocumentEnd   = new DocumentEnd()
}
