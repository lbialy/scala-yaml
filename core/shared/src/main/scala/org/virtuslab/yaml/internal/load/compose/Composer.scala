package org.virtuslab.yaml.internal.load.compose

import scala.annotation.tailrec
import scala.collection.mutable
import org.virtuslab.yaml.Comment
import org.virtuslab.yaml.CommentKind
import org.virtuslab.yaml.Comments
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
      val comments: Boolean,
      private[this] var aliases: java.util.HashMap[Anchor, Node] = null
  ) {
    // own-line comments and blank lines seen and not yet given to a node (comments on only)
    var pending: java.util.ArrayList[Held] = null
    // no node of the current document has been started yet
    var docFirst: Boolean = true

    def getAliases: java.util.HashMap[Anchor, Node] = {
      if (aliases eq null) aliases = new java.util.HashMap[Anchor, Node]
      aliases
    }
  }

  override def fromEvents(events: List[Event], settings: ParseSettings): Either[YamlError, Node] =
    if (events eq Nil) new Left(new ComposerError("No events available"))
    else {
      try {
        val ctx = new Context(
          events,
          settings.maxNestingDepth,
          settings.maxAliasesForCollections,
          settings.duplicateKeys,
          settings.comments
        )
        new Right(finishDocument(ctx, composeNode(ctx)))
      } catch {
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
      settings.duplicateKeys,
      settings.comments
    )

    @tailrec
    def go(out: mutable.ListBuffer[Node]): List[Node] =
      ctx.events match {
        case e :: tail =>
          e.kind match {
            case _: EventKind.StreamEnd.type =>
              ctx.events = tail
              // comments after the last document are end comments of its root
              if (ctx.comments && out.nonEmpty) {
                val last = out.remove(out.size - 1)
                out.addOne(attachEnd(ctx, last))
              }
              out.toList
            case _: EventKind.StreamStart.type | _: EventKind.DocumentEnd =>
              ctx.events = tail
              go(out)
            case k if isCommentEvent(k) =>
              ctx.events = tail
              hold(ctx, k)
              go(out)
            case _ =>
              go(out.addOne(finishDocument(ctx, composeNode(ctx))))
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

  // An own-line comment or a blank line waiting for the node it goes with.
  private final class Held(val blank: Boolean, val text: String, val column: Int)

  private val blankLine = new Comment(CommentKind.BlankLine, "", 0)

  private def isCommentEvent(k: EventKind): Boolean =
    k.isInstanceOf[EventKind.Comment] || (k eq EventKind.BlankLine)

  private def hold(ctx: Context, k: EventKind): Unit =
    if (ctx.comments) {
      if (ctx.pending eq null) ctx.pending = new java.util.ArrayList[Held]
      k match {
        case c: EventKind.Comment => ctx.pending.add(new Held(false, c.text, c.column))
        case _                    => ctx.pending.add(new Held(true, "", 0))
      }
    }

  private def toComment(h: Held, kind: CommentKind): Comment =
    if (h.blank) blankLine else new Comment(kind, h.text, h.column)

  /**
   * The block comments and blank lines for the node that starts now: everything pending, except
   * the blank lines at the very start of a document.
   */
  private def takeBlock(ctx: Context): List[Comment] = {
    val p    = ctx.pending
    var from = 0
    if ((p ne null) && ctx.docFirst) while (from < p.size && p.get(from).blank) from += 1
    ctx.docFirst = false
    if ((p eq null) || p.size <= from) {
      if (p ne null) p.clear()
      Nil
    } else {
      var out: List[Comment] = Nil
      var i                  = p.size
      while (i > from) {
        i -= 1
        out = toComment(p.get(i), CommentKind.Block) :: out
      }
      p.clear()
      out
    }
  }

  /**
   * The end comments of a collection that closes now: the pending comments from the start up to
   * the last one whose column is at least `threshold` (every comment when negative), with the
   * blank lines between them. What follows stays pending for the next node; with no threshold
   * the blank lines that follow are dropped.
   */
  private def takeEnd(ctx: Context, threshold: Int): List[Comment] = {
    val p = ctx.pending
    if ((p eq null) || p.isEmpty) Nil
    else {
      var last = -1
      var i    = 0
      var stop = false
      while (i < p.size && !stop) {
        val h = p.get(i)
        if (!h.blank) {
          if (threshold < 0 || h.column >= threshold) last = i else stop = true
        }
        i += 1
      }
      if (last < 0) {
        if (threshold < 0) p.clear()
        Nil
      } else {
        var out: List[Comment] = Nil
        var j                  = last
        while (j >= 0) {
          out = toComment(p.get(j), CommentKind.End) :: out
          j -= 1
        }
        p.subList(0, last + 1).clear()
        if (threshold < 0) p.clear()
        out
      }
    }
  }

  // An inline comment that comes right after the node that just ended.
  private def takeInline(ctx: Context): Option[Comment] =
    ctx.events match {
      case e :: tail =>
        e.kind match {
          case c: EventKind.Comment if c.inline =>
            ctx.events = tail
            new Some(new Comment(CommentKind.Inline, c.text, c.column))
          case _ => None
        }
      case _ => None
    }

  private def withComments(p: Presentation, c: Comments): Presentation =
    if (c.isEmpty) p else p.withComments(c)

  // The comments of the events up to the end of the document, given to the root as end comments.
  private def finishDocument(ctx: Context, root: Node): Node =
    if (!ctx.comments) root
    else {
      while (ctx.events.nonEmpty && isCommentEvent(ctx.events.head.kind)) {
        hold(ctx, ctx.events.head.kind)
        ctx.events = ctx.events.tail
      }
      ctx.events match {
        case e :: _
            if !(e.kind.isInstanceOf[EventKind.DocumentEnd] || (e.kind eq EventKind.StreamEnd)) =>
          root
        case _ => attachEnd(ctx, root)
      }
    }

  private def attachEnd(ctx: Context, root: Node): Node = {
    val end = takeEnd(ctx, -1)
    if (end.isEmpty) root
    else {
      val c = root.presentation.comments
      val p = root.presentation.withComments(c.withEnd(c.end ::: end))
      root match {
        case s: Node.ScalarNode   => s.copy(presentation = p)
        case s: Node.SequenceNode => s.copy(presentation = p)
        case m: Node.MappingNode  => m.copy(presentation = p)
      }
    }
  }

  // The comments of a collection that closes now. `parent` is the collection around it.
  private def collectionComments(ctx: Context, f: Frame, parent: Frame): Comments = {
    val flow = f.column < 0
    if (flow) Comments(f.blockComments, takeInline(ctx), takeEnd(ctx, -1))
    else {
      // a sequence written at the column of its key owns only comments indented more than it
      val indentless =
        f.isInstanceOf[SeqFrame] && parent.isInstanceOf[MapFrame] && f.presentation.indentation
          .contains(0)
      Comments(Nil, None, takeEnd(ctx, if (indentless) f.column + 1 else f.column))
    }
  }

  // An open collection: the children composed so far.
  // `column` is where the entries of a block collection start (-1: flow, or unknown).
  private sealed abstract class Frame(
      val anchor: Option[Anchor],
      val presentation: Presentation,
      val column: Int
  ) {
    // the block comments of a flow collection, taken when it starts
    var blockComments: List[Comment] = Nil
  }
  private final class SeqFrame(
      anchor: Option[Anchor],
      val tag: Tag,
      presentation: Presentation,
      column: Int
  ) extends Frame(anchor, presentation, column) {
    val children: mutable.ListBuffer[Node] = new mutable.ListBuffer[Node]
    var firstChildPos: Option[Range]       = None
  }
  private final class MapFrame(
      anchor: Option[Anchor],
      val tag: Tag,
      presentation: Presentation,
      column: Int
  ) extends Frame(anchor, presentation, column) {
    val mappings: OrderedNodeMap.Builder = new OrderedNodeMap.Builder
    var key: Node                        = null // waiting for its value
    var firstChildPos: Option[Range]     = None
  }

  // The tag of a node written with one; the non-specific tag `!` says that the kind of the node
  // decides (YAML 1.2.2, 6.9.1), whatever a scalar looks like.
  private def writtenTag(tag: Tag, byKind: Tag): Tag =
    if (tag.value == "!") byKind else tag

  private def collectionTag(metadata: NodeEventMetadata, byKind: Tag): Tag =
    metadata.tag match {
      case Some(t) => writtenTag(t, byKind)
      case _       => byKind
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
        var rest = ctx.events
        while (ctx.comments && rest.nonEmpty && isCommentEvent(rest.head.kind)) rest = rest.tail
        val explicitEnd = rest match {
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
                case Some(t) => writtenTag(t, Tag.str)
                case _       => Tag.resolveTag(s.value, new Some(s.style))
              }
              var sp = rootMarks(scalarPresentation(s), top)
              // an empty node has no place of its own: the comments go on to the next node, except
              // that an empty key starts the line of its entry and takes the ones before it
              if (ctx.comments) {
                if (!(s.value.isEmpty && (s.style eq InternalStyle.Plain))) {
                  sp = withComments(sp, Comments(takeBlock(ctx), takeInline(ctx), Nil))
                } else if (top.isInstanceOf[MapFrame] && (top.asInstanceOf[MapFrame].key eq null)) {
                  sp = withComments(sp, Comments(takeBlock(ctx), None, Nil))
                }
              }
              node = new Node.ScalarNode(s.value, tag, head.pos, sp)
              s.metadata.anchor match {
                case Some(a) => ctx.getAliases.put(a, node)
                case _       =>
              }
            case ss: EventKind.SequenceStart =>
              if (stack.size >= ctx.maxDepth)
                throw new ComposerError(NestingLimit.message(ctx.maxDepth))
              if (ss.flow) {
                val frame = new SeqFrame(
                  ss.metadata.anchor,
                  collectionTag(ss.metadata, Tag.seq),
                  decorate(Presentation.flowCollectionPresentation, ss.metadata),
                  -1
                )
                if (ctx.comments) frame.blockComments = takeBlock(ctx)
                stack.push(frame)
              } else {
                val (p, column) = blockPresentation(ss.metadata, head.pos, top)
                stack.push(
                  new SeqFrame(
                    ss.metadata.anchor,
                    collectionTag(ss.metadata, Tag.seq),
                    p,
                    column
                  )
                )
              }
            case ms: EventKind.MappingStart =>
              if (stack.size >= ctx.maxDepth)
                throw new ComposerError(NestingLimit.message(ctx.maxDepth))
              if (ms.flow) {
                val frame = new MapFrame(
                  ms.metadata.anchor,
                  collectionTag(ms.metadata, Tag.map),
                  decorate(Presentation.flowCollectionPresentation, ms.metadata),
                  -1
                )
                if (ctx.comments) frame.blockComments = takeBlock(ctx)
                stack.push(frame)
              } else {
                val (p, column) = blockPresentation(ms.metadata, head.pos, top)
                stack.push(
                  new MapFrame(
                    ms.metadata.anchor,
                    collectionTag(ms.metadata, Tag.map),
                    p,
                    column
                  )
                )
              }
            case a: EventKind.Alias =>
              // an alias is the one shared node: it cannot carry the comments of this place, so
              // they stay pending and go on to the next node
              ctx.docFirst = false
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
            case ds: EventKind.DocumentStart =>
              explicitStart = ds.explicit
              ctx.docFirst = true
            case c: EventKind.Comment => hold(ctx, c)
            case EventKind.BlankLine  => hold(ctx, EventKind.BlankLine)
            case _: EventKind.SequenceEnd.type if top.isInstanceOf[SeqFrame] =>
              val f = stack.pop().asInstanceOf[SeqFrame]
              val p =
                if (ctx.comments)
                  withComments(f.presentation, collectionComments(ctx, f, stack.peek()))
                else f.presentation
              node = new Node.SequenceNode(
                f.children.result(),
                f.tag,
                f.firstChildPos,
                rootMarks(p, stack.peek())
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
              val p =
                if (ctx.comments)
                  withComments(f.presentation, collectionComments(ctx, f, stack.peek()))
                else f.presentation
              node = new Node.MappingNode(
                f.mappings.result(),
                f.tag,
                f.firstChildPos,
                rootMarks(p, stack.peek())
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
