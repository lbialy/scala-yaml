package org.virtuslab.yaml.internal.load.compose

import scala.annotation.tailrec
import scala.collection.mutable
import org.virtuslab.yaml.ComposerError
import org.virtuslab.yaml.DuplicateKeys
import org.virtuslab.yaml.ParseSettings
import org.virtuslab.yaml.Node
import org.virtuslab.yaml.Presentation
import org.virtuslab.yaml.ScalarStyle
import org.virtuslab.yaml.Range
import org.virtuslab.yaml.Tag
import org.virtuslab.yaml.YamlError
import org.virtuslab.yaml.internal.load.NestingLimit
import org.virtuslab.yaml.internal.load.parse.Anchor
import org.virtuslab.yaml.internal.load.parse.Event
import org.virtuslab.yaml.internal.load.parse.EventKind
import org.virtuslab.yaml.internal.load.parse.NodeEventMetadata
import org.virtuslab.yaml.internal.load.reader.token.{ScalarStyle => InternalStyle}

import scala.util.control.NonFatal
import scala.jdk.CollectionConverters.MapHasAsScala

/**
 * Composing takes a series of serialization events and produces a representation graph.
 * It can fail due to any of several reasons e.g. unexpected event.
 * Returns either [[YamlError]] or [[Node]](s)
 */
trait Composer {
  def fromEvents(events: List[Event]): Either[YamlError, Node] =
    fromEvents(events, ParseSettings.default)
  def fromEvents(events: List[Event], settings: ParseSettings): Either[YamlError, Node]
  def multipleFromEvents(events: List[Event]): Either[YamlError, List[Node]] =
    multipleFromEvents(events, ParseSettings.default)
  def multipleFromEvents(
      events: List[Event],
      settings: ParseSettings
  ): Either[YamlError, List[Node]]
}

object ComposerImpl extends Composer {
  // A lightweight mutable wrapper avoiding `Result` allocation per event.
  private class Context(
      var events: List[Event],
      val maxDepth: Int,
      val maxAliases: Int,
      val duplicateKeys: DuplicateKeys,
      private[this] var aliases: java.util.HashMap[Anchor, Node] = null
  ) {
    def getAliases: java.util.HashMap[Anchor, Node] = {
      if (aliases eq null) aliases = new java.util.HashMap[Anchor, Node]
      aliases
    }
  }

  override def fromEvents(events: List[Event], settings: ParseSettings): Either[YamlError, Node] =
    if (events eq Nil) new Left(new ComposerError("No events available"))
    else {
      try
        new Right(
          composeNode(
            new Context(
              events,
              settings.maxNestingDepth,
              settings.maxAliasesForCollections,
              settings.duplicateKeys
            )
          )
        )
      catch {
        case err: ComposerError => new Left(err)
        case NonFatal(e)        => new Left(unexpected(e))
      }
    }

  override def multipleFromEvents(
      events: List[Event],
      settings: ParseSettings
  ): Either[YamlError, List[Node]] = {
    val ctx = new Context(
      events,
      settings.maxNestingDepth,
      settings.maxAliasesForCollections,
      settings.duplicateKeys
    )

    @tailrec
    def go(out: mutable.ListBuffer[Node]): List[Node] =
      ctx.events match {
        case e :: tail =>
          e.kind match {
            case _: EventKind.StreamEnd.type =>
              ctx.events = tail
              out.toList
            case _: EventKind.StreamStart.type | _: EventKind.DocumentEnd =>
              ctx.events = tail
              go(out)
            case _ =>
              go(out.addOne(composeNode(ctx)))
          }
        case _ => out.toList
      }

    try new Right(go(new mutable.ListBuffer[Node]))
    catch {
      case err: ComposerError => new Left(err)
      case NonFatal(e)        => new Left(unexpected(e))
    }
  }

  private def duplicateKeyMessage(key: Node): String = {
    val where = key.pos match {
      case Some(range) =>
        s" at line ${range.start.line}, column ${range.start.column}\n${range.errorMsg}"
      case None => ""
    }
    val shown = key match {
      case Node.ScalarNode(value, _) => s"'$value'"
      case _                         => "(a collection)"
    }
    s"Duplicate key $shown in a mapping$where " +
      "(set ParseSettings.withDuplicateKeys(DuplicateKeys.KeepLast) to allow it)"
  }

  // Whatever else goes wrong must not escape `parseYaml` as an exception.
  private def unexpected(e: Throwable): ComposerError =
    new ComposerError(s"Unexpected error while composing: ${e.getClass.getName}: ${e.getMessage}")

  // An open collection: the children composed so far.
  // `column` is where the entries of a block collection start (-1: flow, or unknown).
  private sealed abstract class Frame(
      val anchor: Option[Anchor],
      val presentation: Presentation,
      val column: Int
  )
  private final class SeqFrame(anchor: Option[Anchor], presentation: Presentation, column: Int)
      extends Frame(anchor, presentation, column) {
    val children: mutable.ListBuffer[Node] = new mutable.ListBuffer[Node]
    var firstChildPos: Option[Range]       = None
  }
  private final class MapFrame(anchor: Option[Anchor], presentation: Presentation, column: Int)
      extends Frame(anchor, presentation, column) {
    val mappings: OrderedNodeMap.Builder = new OrderedNodeMap.Builder
    var key: Node                        = null // waiting for its value
    var firstChildPos: Option[Range]     = None
  }

  private def scalarPresentation(s: EventKind.Scalar): Presentation = {
    val style  = s.style
    val shared = Presentation.scalar(publicStyle(style, s.metadata.blockHeader))
    decorate(shared, s.metadata)
  }

  private def publicStyle(style: InternalStyle, header: Int): ScalarStyle =
    if (style eq InternalStyle.Plain) ScalarStyle.Plain
    else if (style eq InternalStyle.DoubleQuoted) ScalarStyle.DoubleQuoted
    else if (style eq InternalStyle.SingleQuoted) ScalarStyle.SingleQuoted
    else ScalarStyle.Block.byIndex((if (style eq InternalStyle.Folded) 30 else 0) + header)

  // The anchor name and whether the tag was written; most nodes have neither.
  private def decorate(p: Presentation, metadata: NodeEventMetadata): Presentation =
    if (metadata eq NodeEventMetadata.empty) p
    else {
      val a = if (metadata.anchor.isDefined) p.withAnchor(metadata.anchor.get.anchor) else p
      if (metadata.tag.isDefined) a.withExplicitTag(true) else a
    }

  // The presentation of a block collection whose entries start at `column`; `parent` is the
  // open collection around it.
  private def blockPresentation(
      metadata: NodeEventMetadata,
      pos: Option[Range],
      parent: Frame
  ): (Presentation, Int) =
    pos match {
      case Some(range) =>
        val column       = range.start.column
        val parentColumn = if ((parent eq null) || parent.column < 0) 0 else parent.column
        (decorate(Presentation.blockCollection(column - parentColumn), metadata), column)
      case None => (decorate(Presentation.empty, metadata), -1)
    }

  /**
   * Composes one node. The open collections are on an explicit stack, not on the call stack, so
   * the depth of the document does not matter to the JVM; the nesting limit still applies.
   */
  private def composeNode(ctx: Context): Node = {
    val stack                = new java.util.ArrayDeque[Frame]
    var done                 = null: Node
    var explicitStart        = false
    var aliasesToCollections = 0 // per document: composeNode reads one
    // the root node says whether `---` and `...` were written
    def rootMarks(p: Presentation, parent: Frame): Presentation =
      if (parent ne null) p
      else {
        val explicitEnd = ctx.events match {
          case e :: _ =>
            e.kind match {
              case d: EventKind.DocumentEnd => d.explicit
              case _                        => false
            }
          case _ => false
        }
        if (explicitStart || explicitEnd) p.withDocumentMarkers(explicitStart, explicitEnd) else p
      }

    while (done eq null) {
      ctx.events match {
        case head :: tail =>
          ctx.events = tail
          val top  = stack.peek() // null when no collection is open
          var node = null: Node
          head.kind match {
            case s: EventKind.Scalar =>
              val tag = s.metadata.tag match {
                case Some(t) => t
                case _       => Tag.resolveTag(s.value, new Some(s.style))
              }
              node =
                new Node.ScalarNode(s.value, tag, head.pos, rootMarks(scalarPresentation(s), top))
              s.metadata.anchor match {
                case Some(a) => ctx.getAliases.put(a, node)
                case _       =>
              }
            case ss: EventKind.SequenceStart =>
              if (stack.size >= ctx.maxDepth)
                throw new ComposerError(NestingLimit.message(ctx.maxDepth))
              if (ss.flow) {
                stack.push(
                  new SeqFrame(
                    ss.metadata.anchor,
                    decorate(Presentation.flowCollectionPresentation, ss.metadata),
                    -1
                  )
                )
              } else {
                val (p, column) = blockPresentation(ss.metadata, head.pos, top)
                stack.push(new SeqFrame(ss.metadata.anchor, p, column))
              }
            case ms: EventKind.MappingStart =>
              if (stack.size >= ctx.maxDepth)
                throw new ComposerError(NestingLimit.message(ctx.maxDepth))
              if (ms.flow) {
                stack.push(
                  new MapFrame(
                    ms.metadata.anchor,
                    decorate(Presentation.flowCollectionPresentation, ms.metadata),
                    -1
                  )
                )
              } else {
                val (p, column) = blockPresentation(ms.metadata, head.pos, top)
                stack.push(new MapFrame(ms.metadata.anchor, p, column))
              }
            case a: EventKind.Alias =>
              node = ctx.getAliases.get(a.id)
              if (node eq null) throw new ComposerError(s"There is no anchor for ${a.id} alias")
              // an alias to a collection can stand for a lot of nodes: bound how many there are
              if (!node.isInstanceOf[Node.ScalarNode]) {
                aliasesToCollections += 1
                if (aliasesToCollections > ctx.maxAliases) {
                  throw new ComposerError(
                    s"The document has more than ${ctx.maxAliases} aliases to collections " +
                      "(alias limit, see ParseSettings.withMaxAliasesForCollections)"
                  )
                }
              }
            case _: EventKind.StreamStart.type =>
            case ds: EventKind.DocumentStart   => explicitStart = ds.explicit
            case _: EventKind.SequenceEnd.type if top.isInstanceOf[SeqFrame] =>
              val f = stack.pop().asInstanceOf[SeqFrame]
              node = new Node.SequenceNode(
                f.children.result(),
                Tag.seq,
                f.firstChildPos,
                rootMarks(f.presentation, stack.peek())
              )
              if (f.anchor.isDefined) ctx.getAliases.put(f.anchor.get, node)
            case _: EventKind.MappingEnd.type
                if top.isInstanceOf[MapFrame] && (top.asInstanceOf[MapFrame].key eq null) =>
              val f = stack.pop().asInstanceOf[MapFrame]
              // keys must be unique: fail, or keep the last value of a repeated key
              if (ctx.duplicateKeys eq DuplicateKeys.Error) {
                val duplicate = f.mappings.firstDuplicate()
                if (duplicate ne null) throw new ComposerError(duplicateKeyMessage(duplicate))
              } else f.mappings.keepLast()
              node = new Node.MappingNode(
                f.mappings.result(),
                Tag.map,
                f.firstChildPos,
                rootMarks(f.presentation, stack.peek())
              )
              if (f.anchor.isDefined) ctx.getAliases.put(f.anchor.get, node)
            case event => throw new ComposerError(s"Expected YAML node, but found: $event")
          }
          if (node ne null) {
            val parent = stack.peek()
            parent match {
              case null => done = node
              case f: SeqFrame =>
                if (f.firstChildPos eq None) f.firstChildPos = node.pos
                f.children.addOne(node)
              case f: MapFrame =>
                if (f.key eq null) f.key = node
                else {
                  f.mappings.addOne(f.key, node)
                  f.firstChildPos = f.key.pos
                  f.key = null
                }
            }
          }
        case _ =>
          stack.peek() match {
            case _: SeqFrame => throw new ComposerError("Not found SequenceEnd event for sequence")
            case _: MapFrame => throw new ComposerError("Not found MappingEnd event for mapping")
            case null        => throw new ComposerError("No events available")
          }
      }
    }
    done
  }
}
