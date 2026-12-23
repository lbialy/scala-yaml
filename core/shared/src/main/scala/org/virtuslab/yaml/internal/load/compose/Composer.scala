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
      val events: EventSource,
      val maxDepth: Int,
      val maxAliases: Int,
      val duplicateKeys: DuplicateKeys,
      val comments: Boolean,
      val mergeKeys: Boolean,
      private[this] var aliases: java.util.HashMap[Anchor, Node] = null
  ) {
    // own-line comments and blank lines seen and not yet given to a node (comments on only)
    var pending: java.util.ArrayList[Held] = null
    // the document being composed: whether `---` was written, and its aliases to collections
    var explicitStart: Boolean    = false
    var aliasesToCollections: Int = 0

    def getAliases: java.util.HashMap[Anchor, Node] = {
      if (aliases eq null) aliases = new java.util.HashMap[Anchor, Node]
      aliases
    }
  }

  override def fromEvents(events: List[Event], settings: ParseSettings): Either[YamlError, Node] =
    fromEvents(new EventSource.FromList(events), settings)

  /** Composes the first document of `events`, and reads no further than that takes. */
  private[yaml] def fromEvents(
      events: EventSource,
      settings: ParseSettings
  ): Either[YamlError, Node] =
    try {
      if (events.peek() eq null) throw new ComposerError("No events available")
      val ctx = new Context(
        events,
        settings.maxNestingDepth,
        settings.maxAliasesForCollections,
        settings.duplicateKeys,
        settings.comments,
        settings.mergeKeys
      )
      new Right(
        if (skipToDocument(ctx)) {
          val root = finishDocument(ctx, composeNode(ctx))
          if (ctx.comments) finishStream(ctx, root) else root
        } else emptyStream(ctx)
      )
    } catch {
      case err: YamlError => new Left(err)
      case NonFatal(e)    => new Left(unexpected(e))
    }

  override def multipleFromEvents(
      events: List[Event],
      settings: ParseSettings
  ): Either[YamlError, List[Node]] = {
    val ctx = new Context(
      new EventSource.FromList(events),
      settings.maxNestingDepth,
      settings.maxAliasesForCollections,
      settings.duplicateKeys,
      settings.comments,
      settings.mergeKeys
    )

    @tailrec
    def go(out: mutable.ListBuffer[Node]): List[Node] = {
      val e = ctx.events.peek()
      if (e eq null) out.toList
      else
        e.kind match {
          case _: EventKind.StreamEnd.type =>
            ctx.events.skip()
            // comments after the last document are end comments of its root
            if (ctx.comments && out.nonEmpty) {
              val last = out.remove(out.size - 1)
              out.addOne(attachStreamEnd(ctx, last))
            }
            out.toList
          case _: EventKind.StreamStart.type | _: EventKind.DocumentEnd =>
            ctx.events.skip()
            go(out)
          case k if isCommentEvent(k) =>
            ctx.events.skip()
            hold(ctx, k)
            go(out)
          case _ =>
            go(out.addOne(finishDocument(ctx, composeNode(ctx))))
        }
    }

    try new Right(go(new mutable.ListBuffer[Node]))
    catch {
      case err: ComposerError => new Left(err)
      case NonFatal(e)        => new Left(unexpected(e))
    }
  }

  // Goes to the start of the first document; false when the stream ends without one.
  @tailrec
  private def skipToDocument(ctx: Context): Boolean = {
    val e = ctx.events.peek()
    if (e eq null) true
    else {
      val k = e.kind
      if (isCommentEvent(k)) {
        ctx.events.skip()
        hold(ctx, k)
        skipToDocument(ctx)
      } else if (k eq EventKind.StreamStart) {
        ctx.events.skip()
        skipToDocument(ctx)
      } else k ne EventKind.StreamEnd
    }
  }

  // What a stream without documents is when one is asked for: an empty node, as the document of a
  // lone `---` is, with the comments of the stream.
  private def emptyStream(ctx: Context): Node =
    new Node.ScalarNode(
      "",
      Tag.nullTag,
      None,
      withComments(Presentation.scalar(ScalarStyle.Plain), Comments(takeBlock(ctx)))
    )

  // Comments between the `...` of the only document and the end of the stream.
  private def finishStream(ctx: Context, root: Node): Node = {
    var n    = 0
    var next = ctx.events.peek()
    while (
      (next ne null) &&
      (isCommentEvent(next.kind) || next.kind.isInstanceOf[EventKind.DocumentEnd])
    ) {
      n += 1
      next = ctx.events.peek(n)
    }
    if ((next eq null) || (next.kind ne EventKind.StreamEnd)) root // another document
    else {
      while (n > 0) {
        val kind = ctx.events.next().kind
        if (isCommentEvent(kind)) hold(ctx, kind)
        n -= 1
      }
      attachStreamEnd(ctx, root)
    }
  }

  private def attachStreamEnd(ctx: Context, root: Node): Node = {
    markOutside(ctx)
    attachEnd(ctx, root)
  }

  // where a node is, for an error message
  private def at(node: Node): String = node.pos match {
    case Some(range) =>
      s" at line ${range.start.line}, column ${range.start.column}\n${range.errorMsg}"
    case None => ""
  }

  // The merge key: a plain `<<` (without a tag), or a scalar tagged `!!merge`.
  private def isMergeKey(key: Node): Boolean = key match {
    case s: Node.ScalarNode =>
      if (s.tag eq Tag.str) {
        s.value == "<<" && !s.presentation.explicitTag &&
        s.presentation.scalarStyle.contains(ScalarStyle.Plain)
      } else s.tag.value == "tag:yaml.org,2002:merge"
    case _ => false
  }

  // Keeps the entry of a merge key apart from the ordinary entries, until the mapping closes.
  private def holdMerge(ctx: Context, f: MapFrame, value: Node, isAlias: Boolean): Unit = {
    val valid = value match {
      case _: Node.MappingNode  => true
      case s: Node.SequenceNode => s.nodes.forall(_.isInstanceOf[Node.MappingNode])
      case _                    => false
    }
    if (!valid) {
      throw new ComposerError(
        s"The value of a merge key must be a mapping or a sequence of mappings${at(f.key)} " +
          "(set ParseSettings.withMergeKeys(false) to read `<<` as an ordinary key)"
      )
    }
    if ((f.mergeKey ne null) && (ctx.duplicateKeys eq DuplicateKeys.Error))
      throw new ComposerError(duplicateKeyMessage(f.key))
    f.mergeKey = f.key
    f.mergeValue = value
    if (ctx.comments) {
      // the entry is not in the result: its comments go on to the next node
      if (!isAlias) holdFirst(ctx, value.presentation.comments)
      holdFirst(ctx, f.key.presentation.comments)
    }
  }

  // The entries of a mapping with a merge key: the merged ones that the mapping does not have
  // itself, the first of the merged mappings winning, then its own.
  private def merged(own: OrderedNodeMap, value: Node): OrderedNodeMap = {
    val out  = new OrderedNodeMap.Builder
    val seen = new java.util.HashSet[Node]
    def add(from: Node): Unit = from match {
      case m: Node.MappingNode =>
        m.mappings.foreach { case (k, v) => if (!own.contains(k) && seen.add(k)) out.addOne(k, v) }
      case _ =>
    }
    value match {
      case s: Node.SequenceNode => s.nodes.foreach(add)
      case m                    => add(m)
    }
    own.foreach { case (k, v) => out.addOne(k, v) }
    out.result()
  }

  private def duplicateKeyMessage(key: Node): String = {
    val shown = key match {
      case Node.ScalarNode(value, _) => s"'$value'"
      case _                         => "(a collection)"
    }
    s"Duplicate key $shown in a mapping${at(key)} " +
      "(set ParseSettings.withDuplicateKeys(DuplicateKeys.KeepLast) to allow it)"
  }

  // Whatever else goes wrong must not escape `parseYaml` as an exception.
  private def unexpected(e: Throwable): ComposerError =
    new ComposerError(s"Unexpected error while composing: ${e.getClass.getName}: ${e.getMessage}")

  // An own-line comment or a blank line waiting for the node it goes with.
  private final class Held(val blank: Boolean, val text: String, val column: Int) {
    var outside: Boolean = false // of the document markers, see `Comment.outside`
  }

  // everything pending was written before the `---` that comes now, or after the last `...`
  private def markOutside(ctx: Context): Unit =
    if (ctx.pending ne null) ctx.pending.forEach(h => h.outside = true)

  private val blankLine        = new Comment(CommentKind.BlankLine, "", 0)
  private val outsideBlankLine = new Comment(CommentKind.BlankLine, "", 0, true)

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

  // comments of a node that is not in the result, before the ones that are pending already
  private def holdFirst(ctx: Context, comments: Comments): Unit =
    if (!comments.isEmpty) {
      if (ctx.pending eq null) ctx.pending = new java.util.ArrayList[Held]
      var i = 0
      (comments.block ::: comments.inline.toList ::: comments.end).foreach { c =>
        val h = new Held(c.isBlankLine, c.text, c.column)
        h.outside = c.outside
        ctx.pending.add(i, h)
        i += 1
      }
    }

  private def toComment(h: Held, kind: CommentKind): Comment =
    if (h.blank) { if (h.outside) outsideBlankLine else blankLine }
    else new Comment(kind, h.text, h.column, h.outside)

  /** The block comments and blank lines for the node that starts now: everything pending. */
  private def takeBlock(ctx: Context): List[Comment] = {
    val p = ctx.pending
    if ((p eq null) || p.isEmpty) Nil
    else {
      var out: List[Comment] = Nil
      var i                  = p.size
      while (i > 0) {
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
   * (a flow collection) the blank lines that follow are dropped.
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
  private def takeInline(ctx: Context): Option[Comment] = {
    val e = ctx.events.peek()
    if (e eq null) None
    else
      e.kind match {
        case c: EventKind.Comment if c.inline =>
          ctx.events.skip()
          new Some(new Comment(CommentKind.Inline, c.text, c.column))
        case _ => None
      }
  }

  private def withComments(p: Presentation, c: Comments): Presentation =
    if (c.isEmpty) p else p.withComments(c)

  // The comments of the events up to the end of the document, given to the root as end comments.
  private def finishDocument(ctx: Context, root: Node): Node =
    if (!ctx.comments) root
    else {
      var next = ctx.events.peek()
      while ((next ne null) && isCommentEvent(next.kind)) {
        hold(ctx, next.kind)
        ctx.events.skip()
        next = ctx.events.peek()
      }
      if (
        (next eq null) || next.kind.isInstanceOf[EventKind.DocumentEnd] ||
        (next.kind eq EventKind.StreamEnd)
      ) attachEnd(ctx, root)
      else root
    }

  private def attachEnd(ctx: Context, root: Node): Node = {
    val end = takeBlock(ctx).map { c =>
      if (c.isBlankLine) c else new Comment(CommentKind.End, c.text, c.column, c.outside)
    }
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
    var mergeKey: Node                   = null // `<<`, whose entry is not among `mappings`
    var mergeValue: Node                 = null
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

  // The column where a block collection's entries start, -1 when the event has no position.
  private def blockColumn(pos: Option[Range]): Int =
    if (pos.isDefined) pos.get.startColumn else -1

  // The presentation of a block collection whose entries start at `column` (from blockColumn);
  // `parent` is the open collection around it. Kept apart from blockColumn: a tuple of the two
  // boxes the column on every collection.
  private def blockPresentation(
      metadata: NodeEventMetadata,
      column: Int,
      parent: Frame
  ): Presentation =
    if (column < 0) decorate(Presentation.empty, metadata)
    else {
      val parentColumn = if ((parent eq null) || parent.column < 0) 0 else parent.column
      decorate(Presentation.blockCollection(column - parentColumn), metadata)
    }

  private final class FrameStack {
    private var frames = new Array[Frame](16)
    private var n      = 0
    def size: Int      = n
    def peek(): Frame  = if (n == 0) null else frames(n - 1)
    def push(f: Frame): Unit = {
      if (n == frames.length) frames = java.util.Arrays.copyOf(frames, n * 2)
      frames(n) = f
      n += 1
    }
    def pop(): Frame = {
      n -= 1
      val f = frames(n)
      frames(n) = null
      f
    }
  }

  /**
   * Composes one node. The open collections are on an explicit stack, not on the call stack, so
   * the depth of the document does not matter to the JVM; the nesting limit still applies.
   *
   * The loop only dispatches: each kind of event is handled in a method of its own, so that the
   * loop the JIT compiles stays small and the rare events (comments, aliases, flow collections,
   * merge keys, errors) do not weigh on the common ones.
   */
  private def composeNode(ctx: Context): Node = {
    val stack = new FrameStack
    ctx.explicitStart = false
    ctx.aliasesToCollections = 0 // per document: composeNode reads one
    var done = null: Node
    while (done eq null) {
      val head = ctx.events.next()
      if (head eq null) missingEnd(stack)
      val top  = stack.peek() // null when no collection is open
      val kind = head.kind
      val node = kind match {
        case s: EventKind.Scalar => composeScalar(ctx, s, head.pos, top)
        case _: EventKind.MappingEnd.type
            if top.isInstanceOf[MapFrame] && (top.asInstanceOf[MapFrame].key eq null) =>
          endMapping(ctx, stack)
        case ms: EventKind.MappingStart =>
          startMapping(ctx, stack, ms, head.pos, top)
          null
        case _: EventKind.SequenceEnd.type if top.isInstanceOf[SeqFrame] =>
          endSequence(ctx, stack)
        case ss: EventKind.SequenceStart =>
          startSequence(ctx, stack, ss, head.pos, top)
          null
        case other => otherEvent(ctx, other)
      }
      if (node ne null) {
        val parent = stack.peek()
        if (parent eq null) done = node
        else addChild(ctx, parent, node, kind)
      }
    }
    done
  }

  private def addChild(ctx: Context, parent: Frame, node: Node, kind: EventKind): Unit =
    parent match {
      case f: MapFrame =>
        if (f.key eq null) f.key = node
        else {
          if (ctx.mergeKeys && isMergeKey(f.key))
            holdMerge(ctx, f, node, kind.isInstanceOf[EventKind.Alias])
          else f.mappings.addOne(f.key, node)
          f.firstChildPos = f.key.pos
          f.key = null
        }
      case f: SeqFrame =>
        if (f.firstChildPos eq None) f.firstChildPos = node.pos
        f.children.addOne(node)
    }

  private def missingEnd(stack: FrameStack): Nothing =
    stack.peek() match {
      case _: SeqFrame => throw new ComposerError("Not found SequenceEnd event for sequence")
      case _: MapFrame => throw new ComposerError("Not found MappingEnd event for mapping")
      case _           => throw new ComposerError("No events available")
    }

  // the root node says whether `---` and `...` were written
  private def rootMarks(ctx: Context, p: Presentation, parent: Frame): Presentation =
    if (parent ne null) p
    else {
      var n    = 0
      var next = ctx.events.peek()
      while (ctx.comments && (next ne null) && isCommentEvent(next.kind)) {
        n += 1
        next = ctx.events.peek(n)
      }
      val explicitEnd = (next ne null) && (next.kind match {
        case d: EventKind.DocumentEnd => d.explicit
        case _                        => false
      })
      if (ctx.explicitStart || explicitEnd)
        p.withDocumentMarkers(ctx.explicitStart, explicitEnd)
      else p
    }

  private def composeScalar(
      ctx: Context,
      s: EventKind.Scalar,
      pos: Option[Range],
      top: Frame
  ): Node = {
    val tag = s.metadata.tag match {
      case Some(t) => writtenTag(t, Tag.str)
      case _ =>
        Tag.resolveScalar(
          s.value,
          (s.style eq InternalStyle.DoubleQuoted) || (s.style eq InternalStyle.SingleQuoted)
        )
    }
    var sp = rootMarks(ctx, scalarPresentation(s), top)
    // an empty node has no place of its own: the comments go on to the next node, except
    // that an empty key starts the line of its entry and takes the ones before it, and
    // an empty document has no other node
    if (ctx.comments) {
      if (!(s.value.isEmpty && (s.style eq InternalStyle.Plain))) {
        sp = withComments(sp, Comments(takeBlock(ctx), takeInline(ctx), Nil))
      } else if (
        (top eq null) ||
        top.isInstanceOf[MapFrame] && (top.asInstanceOf[MapFrame].key eq null)
      ) {
        sp = withComments(sp, Comments(takeBlock(ctx), None, Nil))
      }
    }
    val node = new Node.ScalarNode(s.value, tag, pos, sp)
    s.metadata.anchor match {
      case Some(a) => ctx.getAliases.put(a, node)
      case _       =>
    }
    node
  }

  private def startSequence(
      ctx: Context,
      stack: FrameStack,
      ss: EventKind.SequenceStart,
      pos: Option[Range],
      top: Frame
  ): Unit = {
    if (stack.size >= ctx.maxDepth) throw new ComposerError(NestingLimit.message(ctx.maxDepth))
    val tag = collectionTag(ss.metadata, Tag.seq)
    if (ss.flow) {
      val frame = new SeqFrame(
        ss.metadata.anchor,
        tag,
        decorate(Presentation.flowCollectionPresentation, ss.metadata),
        -1
      )
      if (ctx.comments) frame.blockComments = takeBlock(ctx)
      stack.push(frame)
    } else {
      val column = blockColumn(pos)
      stack.push(
        new SeqFrame(ss.metadata.anchor, tag, blockPresentation(ss.metadata, column, top), column)
      )
    }
  }

  private def startMapping(
      ctx: Context,
      stack: FrameStack,
      ms: EventKind.MappingStart,
      pos: Option[Range],
      top: Frame
  ): Unit = {
    if (stack.size >= ctx.maxDepth) throw new ComposerError(NestingLimit.message(ctx.maxDepth))
    val tag = collectionTag(ms.metadata, Tag.map)
    if (ms.flow) {
      val frame = new MapFrame(
        ms.metadata.anchor,
        tag,
        decorate(Presentation.flowCollectionPresentation, ms.metadata),
        -1
      )
      if (ctx.comments) frame.blockComments = takeBlock(ctx)
      stack.push(frame)
    } else {
      val column = blockColumn(pos)
      stack.push(
        new MapFrame(ms.metadata.anchor, tag, blockPresentation(ms.metadata, column, top), column)
      )
    }
  }

  private def endSequence(ctx: Context, stack: FrameStack): Node = {
    val f = stack.pop().asInstanceOf[SeqFrame]
    val p =
      if (ctx.comments) withComments(f.presentation, collectionComments(ctx, f, stack.peek()))
      else f.presentation
    val node = new Node.SequenceNode(
      f.children.result(),
      f.tag,
      f.firstChildPos,
      rootMarks(ctx, p, stack.peek())
    )
    if (f.anchor.isDefined) ctx.getAliases.put(f.anchor.get, node)
    node
  }

  private def endMapping(ctx: Context, stack: FrameStack): Node = {
    val f = stack.pop().asInstanceOf[MapFrame]
    // keys must be unique: fail, or keep the last value of a repeated key
    if (ctx.duplicateKeys eq DuplicateKeys.Error) {
      val duplicate = f.mappings.firstDuplicate()
      if (duplicate ne null) throw new ComposerError(duplicateKeyMessage(duplicate))
    } else f.mappings.keepLast()
    val p =
      if (ctx.comments) withComments(f.presentation, collectionComments(ctx, f, stack.peek()))
      else f.presentation
    val own = f.mappings.result()
    val node = new Node.MappingNode(
      if (f.mergeValue eq null) own else merged(own, f.mergeValue),
      f.tag,
      f.firstChildPos,
      rootMarks(ctx, p, stack.peek())
    )
    if (f.anchor.isDefined) ctx.getAliases.put(f.anchor.get, node)
    node
  }

  // Every other event: an alias gives a node, the rest give none (null).
  private def otherEvent(ctx: Context, kind: EventKind): Node =
    kind match {
      case a: EventKind.Alias =>
        // an alias is the one shared node: it cannot carry the comments of this place, so
        // they stay pending and go on to the next node
        val node = ctx.getAliases.get(a.id)
        if (node eq null) throw new ComposerError(s"There is no anchor for ${a.id} alias")
        // an alias to a collection can stand for a lot of nodes: bound how many there are
        if (!node.isInstanceOf[Node.ScalarNode]) {
          ctx.aliasesToCollections += 1
          if (ctx.aliasesToCollections > ctx.maxAliases) {
            throw new ComposerError(
              s"The document has more than ${ctx.maxAliases} aliases to collections " +
                "(alias limit, see ParseSettings.withMaxAliasesForCollections)"
            )
          }
        }
        node
      case _: EventKind.StreamStart.type => null
      case ds: EventKind.DocumentStart =>
        ctx.explicitStart = ds.explicit
        if (ds.explicit) markOutside(ctx)
        null
      case c: EventKind.Comment =>
        hold(ctx, c)
        null
      case EventKind.BlankLine =>
        hold(ctx, EventKind.BlankLine)
        null
      case event => throw new ComposerError(s"Expected YAML node, but found: $event")
    }
}
