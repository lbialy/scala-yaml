package org.virtuslab.yaml.internal.dump.present

import scala.annotation.{switch, tailrec}
import scala.collection.mutable
import org.virtuslab.yaml.Comment
import org.virtuslab.yaml.Comments
import org.virtuslab.yaml.CoreSchemaTag
import org.virtuslab.yaml.CustomTag
import org.virtuslab.yaml.Tag
import org.virtuslab.yaml.internal.load.parse.NodeEventMetadata
import org.virtuslab.yaml.internal.load.parse.EventKind
import org.virtuslab.yaml.internal.load.parse.EventKind._
import org.virtuslab.yaml.internal.load.reader.token.ScalarStyle

/**
 * Writes events as YAML. Events of nodes that carry a `Presentation` (parsed ones) are written
 * the way they were written in the source: scalar style, flow or block style, the indentation of
 * block collections, document markers, comments and blank lines. Events without one are written
 * as the presenter always has, with the same layout and quoting rules.
 */
object PresenterImpl extends Presenter {

  /** An implicit key has at most 1024 characters (YAML 1.2.2, 8.2.2), counted in the source. */
  private final val MaxImplicitKey = 1000

  override def asString(events: Seq[EventKind]): String = {
    val sb      = new java.lang.StringBuilder
    val stack   = new mutable.Stack[EventKind]
    val steps   = new mutable.Stack[Int] // how far each open block collection moved `indent`
    val newline = System.lineSeparator()
    var indent  = 0
    var toplevelNode  = true // toplevel node shouldn't insert newline and increase indent
    var afterSequence = false
    // the spaces that follow a `-` before a collection that starts on the same line
    var gap = 1
    // the leaf whose block comments were written before the `-` of the element it starts
    var hoisted: EventKind = null
    // the inline comment of a key, written at the end of the line of its entry
    var keyInline: Option[Comment] = None
    // where a block scalar with `+` ended last: empty lines after it would belong to it
    var openEnd = -1

    lazy val all = settleFlowComments(events.toList)
    lazy val explicitStart = all.headOption.exists {
      case d: DocumentStart => d.explicit
      case _                => false
    }
    lazy val explicitEnd = all.lastOption.exists {
      case d: DocumentEnd => d.explicit
      case _              => false
    }
    lazy val content = all.dropWhile(_.isInstanceOf[DocumentStart])
    // the root node, and the first node in it that has a line of its own
    lazy val root: EventKind     = content.headOption.orNull
    lazy val rootLeaf: EventKind = firstLeaf(content)

    def spaces(n: Int): Unit = {
      var k = n
      while (k > 0) {
        sb.append(' ')
        k -= 1
      }
    }

    def atLineStart: Boolean = sb.length() == 0 || sb.charAt(sb.length() - 1) == '\n'

    // the column of the cursor
    def column: Int = sb.length() - (sb.lastIndexOf("\n") + 1)

    // ends the line, with a comment after the node when there is one (kept in its column)
    def endLine(own: Option[Comment] = None): Unit = {
      val c = if (own.isDefined) own else keyInline
      keyInline = None
      if (c.isDefined) {
        spaces(Math.max(1, c.get.column - column))
        sb.append('#').append(c.get.text)
      }
      sb.append(newline)
    }

    // own-line comments and blank lines, at column `at`; the cursor is at the start of a line
    def writeLines(cs: List[Comment], at: Int): Unit = {
      var rest = cs
      // a blank line would become part of the value of a `|+` scalar that has just ended
      if (sb.length() == openEnd) while (rest.nonEmpty && rest.head.isBlankLine) rest = rest.tail
      while (rest.nonEmpty) {
        val c = rest.head
        if (c.isBlankLine) sb.append(newline)
        else {
          spaces(at)
          sb.append('#').append(c.text).append(newline)
        }
        rest = rest.tail
      }
    }

    def comments(metadata: NodeEventMetadata) = metadata.presentation.comments

    // The comments before a node, without those that were written before the `---` already.
    def blockOf(e: EventKind): List[Comment] = {
      val block = comments(metadataOf(e)).block
      if (explicitStart && ((e eq root) || (e eq rootLeaf))) block.filterNot(_.outside) else block
    }

    // The comments after a leaf or a closed collection; at the root, without those that come after
    // the `...`. `metadata` is that of a node that is not on the stack (any more).
    def endOf(metadata: NodeEventMetadata): List[Comment] = {
      val end = comments(metadata).end
      if (explicitEnd && stack.isEmpty) end.filterNot(_.outside) else end
    }

    def metadataOf(e: EventKind): NodeEventMetadata = e match {
      case s: Scalar        => s.metadata
      case m: MappingStart  => m.metadata
      case q: SequenceStart => q.metadata
      case _                => NodeEventMetadata.empty
    }

    def isEmptyCollection(events: List[EventKind]): Boolean = events match {
      case (_: MappingStart) :: MappingEnd :: _   => true
      case (_: SequenceStart) :: SequenceEnd :: _ => true
      case _                                      => false
    }

    // The block comments of what an element of a sequence starts with: a collection that starts
    // on the line of the dash has no line of its own, so the comments of its first entry (or
    // element) are written before the dash.
    def firstLeaf(events: List[EventKind]): EventKind = events match {
      case (_: MappingStart | _: SequenceStart) :: rest =>
        rest match {
          case (_: MappingStart | _: SequenceStart) :: _
              if !isFlow(rest.head) && !isEmptyCollection(rest) =>
            firstLeaf(rest)
          case leaf :: _ => leaf
          case Nil       => null
        }
      case _ => null
    }

    def isFlow(e: EventKind): Boolean = e match {
      case m: MappingStart  => m.flow
      case q: SequenceStart => q.flow
      case _                => false
    }

    // `events` starts with the start of a collection: its events up to and with its end
    def subtree(events: List[EventKind]): (List[EventKind], List[EventKind]) = {
      val out   = new mutable.ListBuffer[EventKind]
      var rest  = events
      var depth = 0
      while ({
        val e = rest.head
        e match {
          case _: MappingStart | _: SequenceStart => depth += 1
          case MappingEnd | SequenceEnd           => depth -= 1
          case _                                  =>
        }
        out += e
        rest = rest.tail
        depth > 0
      }) ()
      (out.toList, rest)
    }

    // A flow collection is written in one line, so it cannot hold comments. The end comments of
    // the root may be the ones after the document: they are written after it.
    def flowable(tree: List[EventKind], isRoot: Boolean = false): Boolean =
      (isRoot || comments(metadataOf(tree.head)).end.isEmpty) &&
        tree.tail.forall(e => comments(metadataOf(e)).isEmpty)

    def withComments(e: EventKind, change: Comments => Comments): EventKind = {
      def moved(m: NodeEventMetadata) =
        m.copy(presentation = m.presentation.withComments(change(m.presentation.comments)))
      e match {
        case s: Scalar        => s.copy(metadata = moved(s.metadata))
        case m: MappingStart  => m.copy(metadata = moved(m.metadata))
        case q: SequenceStart => q.copy(metadata = moved(q.metadata))
        case other            => other
      }
    }

    // A flow collection that has to be written in block style has no line of its own any more: the
    // comments before it go to the first node in it that can have them, the one after its bracket
    // becomes an end comment.
    def settleFlowComments(events: List[EventKind]): List[EventKind] = {
      def hasOwn(e: EventKind) = isFlow(e) && {
        val c = comments(metadataOf(e))
        c.block.nonEmpty || c.inline.isDefined
      }
      if (!events.exists(hasOwn)) events
      else {
        val es    = events.toArray
        val first = es.indexWhere(!_.isInstanceOf[DocumentStart])
        var i     = 0
        while (i < es.length) {
          if (hasOwn(es(i))) {
            val rest = es.toList.drop(i)
            val tree = subtree(rest)._1
            if (!isEmptyCollection(rest) && !flowable(tree, isRoot = i == first)) {
              val own = comments(metadataOf(es(i)))
              val to = tree.tail.indexWhere {
                case _: Scalar => true
                case e         => isFlow(e)
              }
              if (to >= 0) {
                es(i + 1 + to) =
                  withComments(es(i + 1 + to), c => c.withBlock(own.block ::: c.block))
              }
              es(i) = withComments(
                es(i),
                c => {
                  val before = if (to >= 0) Nil else own.block
                  val after =
                    if (i == first) own.inline.toList ::: c.end else c.end ::: own.inline.toList
                  Comments(e = before ::: after)
                }
              )
            }
          }
          i += 1
        }
        es.toList
      }
    }

    @tailrec
    def serializeNode(events: List[EventKind]): List[EventKind] = events match {
      case head :: tail =>
        head match {
          case s: Scalar =>
            if (isBlockScalar(s)) writeBlockScalar(s)
            else {
              val c    = comments(s.metadata)
              val bare = isBareEmpty(s)
              leafPrefix(blockOf(s), head, space = !bare)
              if (!bare) serializeScalar(s)
              // an empty document is nothing at all, not an empty line
              if (!(bare && stack.isEmpty && c.inline.isEmpty)) endLine(c.inline)
              writeLines(endOf(s.metadata), indent)
            }
            tail
          // Empty collections have no block form, so write them in flow style
          case a: Alias =>
            leafPrefix(Nil, null, space = true)
            sb.append('*').append(a.id.anchor)
            endLine()
            tail
          case m: MappingStart if tail.headOption.contains(MappingEnd) =>
            serializeEmptyCollection("{}", m, m.metadata)
            tail.tail
          case s: SequenceStart if tail.headOption.contains(SequenceEnd) =>
            serializeEmptyCollection("[]", s, s.metadata)
            tail.tail
          case m: MappingStart if m.flow && flowable(subtree(events)._1, stack.isEmpty) =>
            serializeFlow(events, m.metadata)
          case s: SequenceStart if s.flow && flowable(subtree(events)._1, stack.isEmpty) =>
            serializeFlow(events, s.metadata)
          case m: MappingStart =>
            hoistBlockComments(events)
            insertSequencePadding()
            pushAndIncreaseIndent(m, properties(m.metadata), stepOf(m))
            serializeMapping(tail)
          case s: SequenceStart =>
            hoistBlockComments(events)
            insertSequencePadding()
            pushAndIncreaseIndent(s, properties(s.metadata), stepOf(s))
            serializeSequence(tail)
          case _ => serializeNode(tail)
        }
      case _ => Nil
    }

    // a scalar, an alias, an empty collection or one written in flow style
    def isLeaf(events: List[EventKind]): Boolean =
      metadataOf(events.head) match {
        case _ if isEmptyCollection(events) => true
        case _ =>
          events.head match {
            case _: MappingStart | _: SequenceStart =>
              isFlow(events.head) && flowable(subtree(events)._1)
            case _ => true
          }
      }

    // Whether a block collection starts on the line of the `?` or `:` before it: when it was
    // parsed, is indented enough, and nothing has to come between.
    def isCompact(events: List[EventKind]): Boolean = !isLeaf(events) && {
      val metadata = metadataOf(events.head)
      val leaf     = firstLeaf(events)
      metadata.presentation.indentation.exists(_ >= 2) && (properties(metadata) eq null) &&
      ((leaf eq null) || (leaf eq hoisted) || blockOf(leaf).isEmpty)
    }

    // How far the entries of a block collection are from its parent's: as written, or 2. Only a
    // sequence that is the key or the value of a mapping can be at the parent's column; the root
    // of a parsed document has the step 0 too, and may have been put inside another node since.
    def stepOf(collection: EventKind): Int =
      metadataOf(collection).presentation.indentation match {
        case Some(0) =>
          val atKey = collection.isInstanceOf[SequenceStart] &&
            stack.headOption.exists(_.isInstanceOf[MappingStart])
          if (atKey) 0 else 2
        case Some(n) => n
        case None    => 2
      }

    // a collection that starts on the line of a dash writes the block comments of its first leaf
    // before the dash
    def hoistBlockComments(events: List[EventKind]): Unit =
      if (stack.headOption.exists(_.isInstanceOf[SequenceStart]) && !afterSequence) {
        val leaf = firstLeaf(events)
        if (leaf ne null) {
          val block = blockOf(leaf)
          if (block.nonEmpty && (leaf ne hoisted)) {
            writeLines(block, indent)
            hoisted = leaf
          }
        }
      }

    // What comes before a leaf (a scalar, an alias, an empty or flow collection): its block
    // comments, the `-` of a sequence element, the space after a colon or a dash.
    def leafPrefix(block: List[Comment], leaf: EventKind, space: Boolean): Unit = {
      val mine = block.nonEmpty && (leaf ne hoisted)
      // the line of the key can hold one comment only
      val twoInline = keyInline.isDefined && (leaf ne null) &&
        comments(metadataOf(leaf)).inline.isDefined
      if (
        (mine || twoInline) && !atLineStart && !afterSequence && stack.headOption.exists(
          _.isInstanceOf[MappingStart]
        )
      ) {
        // the value of an entry with comments before it: it goes on its own line under the key
        endLine()
        writeLines(block, indent + 2)
        spaces(indent + 2)
      } else {
        if (mine && atLineStart && !afterSequence) writeLines(block, indent)
        insertSequencePadding()
        if (space && !atLineStart) sb.append(' ')
        afterSequence = false
      }
    }

    @tailrec
    def serializeMapping(events: List[EventKind]): List[EventKind] = events match {
      case head :: tail =>
        head match {
          case s: Scalar =>
            startKey(blockOf(head), head)
            val from = sb.length()
            if (!isBareEmpty(s)) serializeScalar(s, key = true)
            endKey(from, comments(s.metadata).inline)
            serializeMapping(serializeNode(tail))
          case a: Alias =>
            // an alias used as a key: the space keeps the `:` out of the alias name
            startKey(Nil, head)
            sb.append('*').append(a.id.anchor).append(" :")
            serializeMapping(serializeNode(tail))
          case _: MappingEnd.type =>
            closeCollection()
            tail
          case _ if isFlow(head) && isLeaf(events) =>
            // a collection written in flow style can be an implicit key: `[a, b]: c`
            val (tree, rest) = subtree(events)
            val c            = comments(metadataOf(head))
            startKey(blockOf(head), head)
            val from = sb.length()
            flowNode(tree.toArray, 0)
            endKey(from, c.inline)
            serializeMapping(serializeNode(rest))
          case _ =>
            // Complex key (e.g. Sequence or Mapping as a key)
            // its first comments go before the `?`, where a comment about the entry is written
            val leaf  = if (isLeaf(events)) head else firstLeaf(events)
            val block = if (leaf eq null) Nil else blockOf(leaf)
            startKey(block, leaf)
            if (block.nonEmpty) hoisted = leaf
            sb.append('?')
            afterSequence = isCompact(events)
            val afterKey = serializeNode(events)
            spaces(indent)
            sb.append(':')
            afterSequence = isCompact(afterKey)
            val afterValue = serializeNode(afterKey)
            serializeMapping(afterValue)
        }
      case _ => Nil
    }

    // the end of an implicit key that starts at `from`: the `:`, after a line break and with a `?`
    // before the key when it is too long to be recognised as an implicit one
    def endKey(from: Int, comment: Option[Comment]): Unit = {
      keyInline = comment
      if (sb.length() - from > MaxImplicitKey) {
        sb.insert(from, "? ")
        endLine()
        spaces(indent)
      }
      sb.append(':')
    }

    // the cursor is where an entry of a mapping starts: after a dash, or at a line start
    def startKey(block: List[Comment], key: EventKind): Unit =
      if (afterSequence) {
        appendGap()
        afterSequence = false
      } else {
        if (block.nonEmpty && (key ne hoisted)) writeLines(block, indent)
        spaces(indent)
      }

    def appendGap(): Unit = {
      spaces(gap)
      gap = 1
    }

    // the end of a block collection: its end comments, then back to the parent's indentation
    def closeCollection(): Unit = {
      val start = stack.pop()
      val step  = steps.pop()
      val end   = endOf(metadataOf(start))
      if (end.nonEmpty) {
        // a sequence at the column of its key owns only comments indented more than its dashes
        val atKey = step == 0 && start.isInstanceOf[SequenceStart] &&
          stack.headOption.exists(_.isInstanceOf[MappingStart])
        writeLines(end, if (atKey) indent + 2 else indent)
      }
      indent -= step
      afterSequence = false
    }

    @tailrec
    def serializeSequence(events: List[EventKind]): List[EventKind] = events match {
      case head :: tail =>
        head match {
          case _: SequenceEnd.type =>
            closeCollection()
            tail
          case _ =>
            serializeSequence(serializeNode(events))
        }
      case _ => Nil
    }

    def insertSequencePadding() = stack.headOption match {
      case Some(_: SequenceStart) =>
        if (afterSequence) {
          appendGap()
          afterSequence = false
        } else spaces(indent)
        sb.append('-')
        afterSequence = true
      case _ => ()
    }

    // `&anchor !tag` of a node, or null
    def properties(metadata: NodeEventMetadata): String = {
      val anchor = metadata.anchor
      val tag    = metadata.tag.map(t => TagFormat.format(t.value))
      if (anchor.isEmpty && tag.isEmpty) null
      else if (tag.isEmpty) "&" + anchor.get.anchor
      else if (anchor.isEmpty) tag.get
      else "&" + anchor.get.anchor + " " + tag.get
    }

    def serializeEmptyCollection(
        flow: String,
        start: EventKind,
        metadata: NodeEventMetadata
    ): Unit = {
      val c = comments(metadata)
      leafPrefix(blockOf(start), start, space = true)
      val props = properties(metadata)
      if (props ne null) sb.append(props).append(' ')
      sb.append(flow)
      endLine(c.inline)
      writeLines(endOf(metadata), indent)
    }

    // A collection in flow style, in one line: `[a, b]`, `{a: 1, b: 2}`.
    def serializeFlow(events: List[EventKind], metadata: NodeEventMetadata): List[EventKind] = {
      val (tree, rest) = subtree(events)
      val c            = comments(metadata)
      leafPrefix(blockOf(events.head), events.head, space = true)
      flowNode(tree.toArray, 0)
      endLine(c.inline)
      writeLines(endOf(metadata), indent)
      rest
    }

    // writes the node at `i` of `es` in flow style and returns the index after it
    def flowNode(es: Array[EventKind], i: Int): Int = es(i) match {
      case s: Scalar =>
        if (!isBareEmpty(s)) serializeScalar(s, flow = true)
        i + 1
      case a: Alias =>
        sb.append('*').append(a.id.anchor)
        i + 1
      case m: MappingStart =>
        val props = properties(m.metadata)
        if (props ne null) sb.append(props).append(' ')
        sb.append('{')
        var j     = i + 1
        var first = true
        while (es(j) ne MappingEnd) {
          if (!first) sb.append(", ")
          first = false
          es(j) match {
            case s: Scalar =>
              if (!isBareEmpty(s)) serializeScalar(s, key = true, flow = true)
              j += 1
            case _: Alias =>
              j = flowNode(es, j)
              sb.append(' ') // keeps the `:` out of the alias name
            case _ => j = flowNode(es, j)
          }
          sb.append(':')
          if (!(es(j) match { case s: Scalar => isBareEmpty(s); case _ => false })) sb.append(' ')
          j = flowNode(es, j)
        }
        sb.append('}')
        j + 1
      case q: SequenceStart =>
        val props = properties(q.metadata)
        if (props ne null) sb.append(props).append(' ')
        sb.append('[')
        var j     = i + 1
        var first = true
        while (es(j) ne SequenceEnd) {
          if (!first) sb.append(", ")
          first = false
          j = flowNode(es, j)
        }
        sb.append(']')
        j + 1
      case _ => i + 1
    }

    // The anchor of a block collection goes on the line of its parent (`key: &a`, `- &a`), the
    // entries on the following lines.
    def pushAndIncreaseIndent(event: EventKind, props: String, step: Int) = {
      if (toplevelNode) {
        toplevelNode = false
        steps.push(0)
        if (props ne null) {
          sb.append(props)
          endLine()
        }
      } else {
        indent += step
        steps.push(step)
        if (props ne null) {
          sb.append(' ').append(props)
          endLine()
          afterSequence = false
        } else if (!afterSequence) endLine()
        else if (step < 2) { // no room for the entries on the line of the dash
          endLine()
          afterSequence = false
        } else gap = step - 1
      }
      stack.prepend(event)
    }

    // A block scalar `|` or `>`: the header, then its lines indented under the node that holds it
    def isBlockScalar(s: Scalar): Boolean =
      ((s.style eq ScalarStyle.Literal) || (s.style eq ScalarStyle.Folded)) &&
        !s.metadata.presentation.isEmpty

    def writeBlockScalar(s: Scalar): Unit = {
      val c = comments(s.metadata)
      leafPrefix(blockOf(s), s, space = true)
      if (s.metadata.anchor.isDefined)
        sb.append('&').append(s.metadata.anchor.get.anchor).append(' ')
      s.metadata.tag match {
        case Some(t: CustomTag) => sb.append(TagFormat.format(t.value)).append(' ')
        case Some(t: CoreSchemaTag) if s.metadata.presentation.explicitTag =>
          sb.append(TagFormat.format(t.value)).append(' ')
        case _ =>
      }
      val value  = s.value
      var folded = s.style eq ScalarStyle.Folded
      var trail  = 0 // the line breaks at the end of the value
      while (trail < value.length && value.charAt(value.length - 1 - trail) == '\n') trail += 1
      val body  = value.substring(0, value.length - trail)
      val lines = if (body.isEmpty) Array.empty[String] else body.split("\n", -1)
      // a folded scalar cannot hold a line that starts with white space
      if (folded && lines.exists(l => l.startsWith(" ") || l.startsWith("\t"))) folded = false
      // chomping: as written when it agrees with the value, else what the value needs
      // (a value of nothing but line breaks has no line with content: only `keep` can hold it)
      val chomping =
        if (trail == 0) "-"
        else if (trail == 1 && lines.nonEmpty) ""
        else "+"
      sb.append(if (folded) '>' else '|')
      // content that starts with white space, or with an empty line, needs the indicator
      val needsIndicator =
        lines.nonEmpty && (lines(0).startsWith(" ") || lines(0).startsWith("\t") || lines(
          0
        ).isEmpty)
      val written = (s.metadata.blockHeader % 10) match {
        case 0 => if (needsIndicator) 2 else 0
        case n => n
      }
      sb.append(chomping)
      if (written > 0) sb.append(written)
      endLine(c.inline)
      val at = indent + (if (written > 0) written else 2)
      var i  = 0
      while (i < lines.length) {
        val l = lines(i)
        if (l.isEmpty) sb.append(newline)
        else {
          spaces(at)
          sb.append(l).append(newline)
          // folded: n line breaks in the value between two lines are n empty lines in the source
          if (folded) {
            var j = i + 1
            while (j < lines.length && lines(j).isEmpty) j += 1
            if (j < lines.length) {
              var blanks = j - i // the empty lines between, and one more
              while (blanks > 0) {
                sb.append(newline)
                blanks -= 1
              }
              i = j - 1
            }
          }
        }
        i += 1
      }
      // `keep`: the empty lines at the end of the value (all of its line breaks, when it is empty)
      var extra = if (lines.isEmpty) trail else trail - 1
      while (extra > 0) {
        sb.append(newline)
        extra -= 1
      }
      if (chomping == "+") openEnd = sb.length()
      writeLines(endOf(s.metadata), indent)
    }

    // a node written as nothing: `key:` with no value, `-` with no element, `: value` with no key
    def isBareEmpty(s: Scalar): Boolean =
      s.value.isEmpty && !s.metadata.presentation.isEmpty && (s.style eq ScalarStyle.Plain) &&
        s.metadata.anchor.isEmpty && !s.metadata.presentation.explicitTag &&
        s.metadata.tag.forall(_ == Tag.nullTag)

    // Whether a plain scalar can hold `s`: what `requiresDoubleQuoting` finds besides that is
    // that an untagged `s` would not read as a string, which does not matter next to a tag.
    def fitsPlain(s: String): Boolean =
      !requiresDoubleQuoting(s) || Tag.resolveTag(s) != Tag.str

    def serializeScalar(s: Scalar, key: Boolean = false, flow: Boolean = false) = {
      if (s.metadata.anchor.isDefined)
        sb.append('&').append(s.metadata.anchor.get.anchor).append(' ')
      val value    = s.value
      val style    = s.style
      val tag      = s.metadata.tag
      val custom   = tag.exists(_.isInstanceOf[CustomTag])
      val faithful = !s.metadata.presentation.isEmpty
      // a tag that was written (`!!str 12`) says what the value is: no quoting is needed
      val explicitCore =
        faithful && s.metadata.presentation.explicitTag && tag.exists(_.isInstanceOf[CoreSchemaTag])
      if (custom || explicitCore) sb.append(TagFormat.format(tag.get.value)).append(' ')
      val props = s.metadata.anchor.isDefined || custom || explicitCore
      if (
        faithful && (custom || explicitCore) && (style eq ScalarStyle.Plain) &&
        fitsPlain(value) && !(flow && hasFlowIndicator(value))
      ) sb.append(value)
      else if (custom || tag.isEmpty || tag.contains(Tag.str) || explicitCore) {
        if (faithful && (style eq ScalarStyle.SingleQuoted)) {
          // as written, but a single-quoted scalar cannot hold escapes: a line break or a
          // control character
          if (needsEscapes(value)) escapeDoubleQuoted(value) else escapeSingleQuoted(value)
        } else if (
          (style eq ScalarStyle.DoubleQuoted) || (style eq ScalarStyle.Literal) ||
          (style eq ScalarStyle.Folded) || requiresDoubleQuoting(value) ||
          flow && hasFlowIndicator(value)
        ) escapeDoubleQuoted(value)
        else if (key && !faithful && value == "<<") escapeDoubleQuoted(value) // not a merge key
        else if (style eq ScalarStyle.Plain) sb.append(value)
        else if (style eq ScalarStyle.SingleQuoted) escapeSingleQuoted(value)
      } else if (tag.contains(Tag.nullTag)) {
        if (faithful && (style eq ScalarStyle.Plain) && !(value.isEmpty && !props && (flow || key)))
          sb.append(value)
        else sb.append(if (key) "!!null \"\"" else "!!null")
      } else sb.append(value)
      // nothing after the properties: as a key, the space keeps the `:` out of them
      if (props && !key && sb.charAt(sb.length() - 1) == ' ') sb.setLength(sb.length() - 1)
    }

    def hasFlowIndicator(s: String): Boolean =
      s.indexOf(',') >= 0 || s.indexOf('[') >= 0 || s.indexOf(']') >= 0 ||
        s.indexOf('{') >= 0 || s.indexOf('}') >= 0

    def needsEscapes(s: String): Boolean = {
      var i = 0
      while (i < s.length) {
        val c = s.charAt(i)
        if (c == '\n' || c == '\r' || isCharNonPrintable(c)) return true
        i += 1
      }
      false
    }

    def requiresDoubleQuoting(s: String): Boolean = {
      val len = s.length
      if (len == 0) return true
      var c     = s.charAt(0)
      val cLast = s.charAt(len - 1)
      if (cLast == ':' || Character.isWhitespace(cLast)) return true
      // a document marker, when it is written at the start of a line
      if (
        (s.startsWith("---") || s.startsWith("...")) &&
        (len == 3 || Character.isWhitespace(s.charAt(3)))
      ) return true
      (c: @switch) match {
        case 'n' | 'N' | '~' =>
          if (Tag.nullPattern.pattern.matcher(s).matches) return true
        case 'f' | 'F' =>
          if (Tag.falsePattern.pattern.matcher(s).matches) return true
        case 't' | 'T' =>
          if (Tag.truePattern.pattern.matcher(s).matches) return true
        case '-' =>
          if (
            len == 1 || Character.isWhitespace(s.charAt(1)) ||
            Tag.int10Pattern.pattern.matcher(s).matches ||
            Tag.floatPattern.pattern.matcher(s).matches ||
            Tag.minusInfinity.pattern.matcher(s).matches
          ) return true
        case '+' =>
          if (
            Tag.int10Pattern.pattern.matcher(s).matches ||
            Tag.floatPattern.pattern.matcher(s).matches ||
            Tag.plusInfinity.pattern.matcher(s).matches
          ) return true
        case '0' =>
          if (
            Tag.int8Pattern.pattern.matcher(s).matches ||
            Tag.int16Pattern.pattern.matcher(s).matches ||
            Tag.int10Pattern.pattern.matcher(s).matches ||
            Tag.floatPattern.pattern.matcher(s).matches
          ) return true
        case '1' | '2' | '3' | '4' | '5' | '6' | '7' | '8' | '9' =>
          if (
            Tag.int10Pattern.pattern.matcher(s).matches ||
            Tag.floatPattern.pattern.matcher(s).matches
          ) return true
        case '.' =>
          if (
            Tag.floatPattern.pattern.matcher(s).matches ||
            Tag.nan.pattern.matcher(s).matches ||
            Tag.plusInfinity.pattern.matcher(s).matches
          ) return true
        case '?' | ':' =>
          if (len == 1 || Character.isWhitespace(s.charAt(1))) return true
        case ',' | '[' | ']' | '{' | '}' | '#' | '&' | '*' | '!' | '|' | '>' | '\'' | '"' | '%' |
            '@' | '`' =>
          return true
        case _ =>
          if (isCharNonPrintable(c) || Character.isWhitespace(c)) return true
      }
      var prev = c
      var i    = 1
      while (i < len) {
        c = s.charAt(i)
        i += 1
        if (isCharNonPrintable(c) || prev == ':' && c == ' ' || prev == ' ' && c == '#') return true
        prev = c
      }
      false
    }

    def escapeDoubleQuoted(s: String): Unit = {
      sb.append('"')
      val len = s.length
      var i   = 0
      while (i < len) {
        val c = s.charAt(i)
        (c: @switch) match {
          case '"'  => sb.append("\\\"")
          case '\\' => sb.append("\\\\")
          case '\n' => sb.append("\\n")
          case '\r' => sb.append("\\r")
          case '\t' => sb.append("\\t")
          case '\b' => sb.append("\\b")
          case '\f' => sb.append("\\f")
          case _ =>
            if (isCharNonPrintable(c)) {
              sb.append("\\u")
              sb.append(Character.forDigit((c >> 12) & 0xf, 16))
              sb.append(Character.forDigit((c >> 8) & 0xf, 16))
              sb.append(Character.forDigit((c >> 4) & 0xf, 16))
              sb.append(Character.forDigit(c & 0xf, 16))
            } else sb.append(c)
        }
        i += 1
      }
      sb.append('"')
    }

    def escapeSingleQuoted(s: String): Unit = {
      sb.append('\'')
      val len = s.length
      var i   = 0
      while (i < len) {
        val c = s.charAt(i)
        if (c == '\'') sb.append(c)
        sb.append(c)
        i += 1
      }
      sb.append('\'')
    }

    def isCharNonPrintable(c: Char): Boolean =
      c <= '\u001F' || // C0 control block
        c == '\u007F' ||
        c >= '\u0080' && c <= '\u009F' || // C1 control block
        c == '\uFFFE' || c == '\uFFFF'

    if (explicitStart) {
      writeLines(comments(metadataOf(root)).block.filter(_.outside), 0)
      writeLines(comments(metadataOf(rootLeaf)).block.filter(_.outside), 0)
      sb.append("---").append(newline)
    }
    serializeNode(all)
    if (explicitEnd) {
      sb.append("...").append(newline)
      writeLines(comments(metadataOf(root)).end.filter(_.outside), 0)
    }
    sb.toString
  }
}
