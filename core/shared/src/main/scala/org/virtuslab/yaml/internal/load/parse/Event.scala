package org.virtuslab.yaml.internal.load.parse

import org.virtuslab.yaml.Node
import org.virtuslab.yaml.Presentation
import org.virtuslab.yaml.Range
import org.virtuslab.yaml.Tag
import org.virtuslab.yaml.internal.load.reader.token.ScalarStyle

/** 
 * 
 * Valid sequence of events should obey following grammar
 * stream ::= STREAM-START document* STREAM-END
 * document ::= DOCUMENT-START node DOCUMENT-END
 * node ::= ALIAS | SCALAR | sequence | mapping  
 * sequence ::= SEQUENCE-START node* SEQUENCE-END
 * mapping ::= MAPPING-START (node node)* MAPPING-END
 */
final case class Event(kind: EventKind, pos: Option[Range])
object Event {
  import EventKind._

  val streamStart = Event(StreamStart, None)
  val streamEnd   = Event(StreamEnd, None)

  def apply(kind: EventKind, pos: Range): Event = new Event(kind, new Some(pos))
}

sealed abstract class EventKind
object EventKind {
  case object StreamStart                             extends EventKind
  case object StreamEnd                               extends EventKind
  case class DocumentStart(explicit: Boolean = false) extends EventKind
  case class DocumentEnd(explicit: Boolean = false)   extends EventKind

  case class Alias(id: Anchor) extends EventKind
  case class Scalar(
      value: String,
      style: ScalarStyle = ScalarStyle.Plain,
      metadata: NodeEventMetadata = NodeEventMetadata.empty
  ) extends EventKind

  /** `flow` is true for `[ ... ]`, false for a block sequence. */
  case class SequenceStart(
      metadata: NodeEventMetadata = NodeEventMetadata.empty,
      flow: Boolean = false
  ) extends EventKind
  case object SequenceEnd extends EventKind

  /**
   * Only with comments on. A comment before the event that follows it: `text` is what follows
   * the `#`, `inline` says that something precedes the `#` on its line, `column` is the column
   * of the `#`.
   */
  case class Comment(text: String, inline: Boolean, column: Int) extends EventKind

  /** Only with comments on: a line with nothing on it, between two events. */
  case object BlankLine extends EventKind

  /** `flow` is true for `{ ... }` and for a single pair inside a flow sequence (`[ a: b ]`). */
  case class MappingStart(
      metadata: NodeEventMetadata = NodeEventMetadata.empty,
      flow: Boolean = false
  ) extends EventKind
  case object MappingEnd extends EventKind
}

/**
 * Carries additional information about event which represents YAML node (scalar, start of mapping or sequence).
 * This could be:
 * - anchor
 * - tags (not yet supported)
 * - for a block scalar, its header: the chomping indicator (0 clip, 1 strip, 2 keep) times 10 plus
 *   the explicit indentation indicator (0 when there is none), as in `TokenKind.Scalar`
 */
final case class NodeEventMetadata(
    anchor: Option[Anchor] = None,
    tag: Option[Tag] = None,
    blockHeader: Int = 0,
    // how the node was written (events of the serializer only): see Presentation
    presentation: Presentation = Presentation.empty
) {
  def withPresentation(p: Presentation) = this.copy(presentation = p)
  def withBlockHeader(header: Int)      = this.copy(blockHeader = header)
  def withAnchor(anchor: Anchor)        = this.copy(anchor = new Some(anchor))
  def withTag(tag: Tag)                 = this.copy(tag = new Some(tag))
}

object NodeEventMetadata {
  final val empty                              = new NodeEventMetadata()
  def apply(anchor: Anchor): NodeEventMetadata = new NodeEventMetadata(anchor = new Some(anchor))
  def apply(anchor: Anchor, tag: Tag): NodeEventMetadata =
    new NodeEventMetadata(anchor = Some(anchor), tag = Some(tag))
  def apply(tag: Tag): NodeEventMetadata = new NodeEventMetadata(tag = new Some(tag))
}

class Anchor(val anchor: String) extends AnyVal
object Anchor {
  def apply(anchor: String): Anchor = new Anchor(anchor)
}
