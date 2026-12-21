package org.virtuslab.yaml.internal.load.compose

import scala.annotation.tailrec
import scala.collection.{AbstractMapView, mutable}
import scala.collection.immutable.ListMap
import org.virtuslab.yaml.ComposerError
import org.virtuslab.yaml.ParseSettings
import org.virtuslab.yaml.Node
import org.virtuslab.yaml.Range
import org.virtuslab.yaml.Tag
import org.virtuslab.yaml.YamlError
import org.virtuslab.yaml.internal.load.NestingLimit
import org.virtuslab.yaml.internal.load.parse.Anchor
import org.virtuslab.yaml.internal.load.parse.Event
import org.virtuslab.yaml.internal.load.parse.EventKind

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
      try new Right(composeNode(new Context(events, settings.maxNestingDepth)))
      catch {
        case err: ComposerError => new Left(err)
        case NonFatal(e)        => new Left(unexpected(e))
      }
    }

  override def multipleFromEvents(
      events: List[Event],
      settings: ParseSettings
  ): Either[YamlError, List[Node]] = {
    val ctx = new Context(events, settings.maxNestingDepth)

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

  // Whatever else goes wrong must not escape `parseYaml` as an exception.
  private def unexpected(e: Throwable): ComposerError =
    new ComposerError(s"Unexpected error while composing: ${e.getClass.getName}: ${e.getMessage}")

  // An open collection: the children composed so far.
  private sealed abstract class Frame(val anchor: Option[Anchor])
  private final class SeqFrame(anchor: Option[Anchor]) extends Frame(anchor) {
    val children: mutable.ListBuffer[Node] = new mutable.ListBuffer[Node]
    var firstChildPos: Option[Range]       = None
  }
  private final class MapFrame(anchor: Option[Anchor]) extends Frame(anchor) {
    val mappings: mutable.ListBuffer[(Node, Node)] = new mutable.ListBuffer[(Node, Node)]
    var key: Node                                  = null // waiting for its value
    var firstChildPos: Option[Range]               = None
  }

  /**
   * Composes one node. The open collections are on an explicit stack, not on the call stack, so
   * the depth of the document does not matter to the JVM; the nesting limit still applies.
   */
  private def composeNode(ctx: Context): Node = {
    val stack = new java.util.ArrayDeque[Frame]
    var done  = null: Node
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
              node = new Node.ScalarNode(s.value, tag, head.pos)
              s.metadata.anchor match {
                case Some(a) => ctx.getAliases.put(a, node)
                case _       =>
              }
            case ss: EventKind.SequenceStart =>
              if (stack.size >= ctx.maxDepth)
                throw new ComposerError(NestingLimit.message(ctx.maxDepth))
              stack.push(new SeqFrame(ss.metadata.anchor))
            case ms: EventKind.MappingStart =>
              if (stack.size >= ctx.maxDepth)
                throw new ComposerError(NestingLimit.message(ctx.maxDepth))
              stack.push(new MapFrame(ms.metadata.anchor))
            case a: EventKind.Alias =>
              node = ctx.getAliases.get(a.id)
              if (node eq null) throw new ComposerError(s"There is no anchor for ${a.id} alias")
            case _: EventKind.StreamStart.type | _: EventKind.DocumentStart =>
            case _: EventKind.SequenceEnd.type if top.isInstanceOf[SeqFrame] =>
              val f = stack.pop().asInstanceOf[SeqFrame]
              node = new Node.SequenceNode(f.children.result(), Tag.seq, f.firstChildPos)
              if (f.anchor.isDefined) ctx.getAliases.put(f.anchor.get, node)
            case _: EventKind.MappingEnd.type
                if top.isInstanceOf[MapFrame] && (top.asInstanceOf[MapFrame].key eq null) =>
              val f        = stack.pop().asInstanceOf[MapFrame]
              val mappings = f.mappings
              node = new Node.MappingNode(
                ListMap
                  .newBuilder[Node, Node]
                  .addAll(new AbstractMapView[Node, Node] {
                    override def iterator: Iterator[(Node, Node)] = mappings.iterator
                    override def get(key: Node): Option[Node]     = None // only iterator is used
                  })
                  .result(),
                Tag.map,
                f.firstChildPos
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
                  f.mappings.addOne((f.key, node))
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
