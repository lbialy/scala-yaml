package org.virtuslab.yaml.internal.dump.serialize

import scala.collection.mutable.Builder
import org.virtuslab.yaml.CoreSchemaTag
import org.virtuslab.yaml.Node
import org.virtuslab.yaml.Presentation
import org.virtuslab.yaml.PrintSettings
import org.virtuslab.yaml.ScalarStyle
import org.virtuslab.yaml.internal.load.reader.token.{ScalarStyle => InternalStyle}
import org.virtuslab.yaml.Tag
import org.virtuslab.yaml.internal.load.parse.Anchor
import org.virtuslab.yaml.internal.load.parse.EventKind
import org.virtuslab.yaml.internal.load.parse.EventKind._
import org.virtuslab.yaml.internal.load.parse.NodeEventMetadata

import scala.collection.immutable.ArraySeq

object SerializerImpl extends Serializer {
  override def toEvents(node: Node, settings: PrintSettings): Seq[EventKind] = {
    val builder = ArraySeq.newBuilder[EventKind]
    val source  = settings.sourceStyle
    val p       = if (source) node.presentation else Presentation.empty
    // the document markers are on the root node
    builder.addOne(
      if (p.explicitDocumentStart) new DocumentStart(explicit = true) else DocumentStart
    )
    convertNode(node, builder, new Anchors, source)
    builder
      .addOne(if (p.explicitDocumentEnd) new DocumentEnd(explicit = true) else DocumentEnd)
      .result()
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
      anchors: Anchors,
      source: Boolean
  ): Unit = {
    val name = anchors.anchorOf(node)
    if ((name ne null) && anchors.alreadyWritten(node)) builder.addOne(new Alias(Anchor(name)))
    else {
      val anchor       = if (name eq null) None else Some(Anchor(name))
      val presentation = if (source) node.presentation else withoutSource(node)
      // a tag that says more than the kind of the collection does, or that was written
      def hasTag(tag: Tag, byKind: Tag): Boolean = tag != byKind || presentation.explicitTag
      def collectionMetadata(tag: Tag, byKind: Tag): NodeEventMetadata =
        new NodeEventMetadata(
          anchor = anchor,
          tag = if (hasTag(tag, byKind)) Some(tag) else None,
          presentation = presentation
        )
      // a collection written the way the source had it, or with an anchor or a tag
      def hasProps(tag: Tag, byKind: Tag): Boolean =
        anchor.isDefined || tag != byKind || !presentation.isEmpty
      builder.addOne(node match {
        case scalar: Node.ScalarNode =>
          presentation.scalarStyle match {
            case Some(b: ScalarStyle.Block) =>
              new Scalar(
                scalar.value,
                if (b.folded) InternalStyle.Folded else InternalStyle.Literal,
                new NodeEventMetadata(
                  anchor = anchor,
                  tag = new Some(scalar.tag),
                  blockHeader = b.index % 30,
                  presentation = presentation
                )
              )
            case style =>
              new Scalar(
                scalar.value,
                style match {
                  case Some(ScalarStyle.DoubleQuoted) => InternalStyle.DoubleQuoted
                  case Some(ScalarStyle.SingleQuoted) => InternalStyle.SingleQuoted
                  case _                              => InternalStyle.Plain
                },
                new NodeEventMetadata(
                  anchor = anchor,
                  tag = new Some(scalar.tag),
                  presentation = presentation
                )
              )
          }
        case mapping: Node.MappingNode =>
          builder.addOne(
            if (!hasProps(mapping.tag, Tag.map)) MappingStart
            else new MappingStart(collectionMetadata(mapping.tag, Tag.map), presentation.flow)
          )
          val it = mapping.mappings.iterator
          while (it.hasNext) {
            val kv = it.next()
            convertNode(kv._1, builder, anchors, source)
            convertNode(kv._2, builder, anchors, source)
          }
          MappingEnd
        case sequence: Node.SequenceNode =>
          builder.addOne(
            if (!hasProps(sequence.tag, Tag.seq)) SequenceStart
            else new SequenceStart(collectionMetadata(sequence.tag, Tag.seq), presentation.flow)
          )
          val it = sequence.nodes.iterator
          while (it.hasNext) convertNode(it.next(), builder, anchors, source)
          SequenceEnd
      })
    }
  }

  // How to write a node without its source style: as one built in code. Only a core tag that the
  // plain value does not resolve to (`!!float 1`) stays, because the node means something else
  // without it.
  private def withoutSource(node: Node): Presentation = node match {
    case s: Node.ScalarNode
        if s.presentation.explicitTag && s.tag.isInstanceOf[CoreSchemaTag] &&
          s.tag != Tag.str && s.tag != Tag.nullTag && Tag.resolveTag(s.value) != s.tag =>
      Presentation.empty.withExplicitTag(true)
    case _ => Presentation.empty
  }

  private val MappingStart  = new MappingStart()
  private val SequenceStart = new SequenceStart()
  private val DocumentStart = new DocumentStart()
  private val DocumentEnd   = new DocumentEnd()
}
