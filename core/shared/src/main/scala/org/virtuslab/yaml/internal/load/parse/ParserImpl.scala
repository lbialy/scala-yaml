package org.virtuslab.yaml.internal.load.parse

import scala.collection.mutable
import scala.util.control.NonFatal
import org.virtuslab.yaml.{ComposerError, ParseSettings, ScannerError}
import org.virtuslab.yaml.internal.load.NestingLimit
import org.virtuslab.yaml.{CoreSchemaTag, CustomTag, ParseError, Range, Tag, YamlError}
import org.virtuslab.yaml.internal.load.TagValue
import org.virtuslab.yaml.internal.load.reader.Tokenizer
import org.virtuslab.yaml.internal.load.reader.token.ScalarStyle
import org.virtuslab.yaml.internal.load.reader.token.TokenKind

import scala.annotation.switch

// The productions, numbered: the parser dispatches on them for every event.
private object Production {
  final val ParseStreamStart         = 0
  final val ParseStreamEnd           = 1
  final val ParseDocumentStart       = 2
  final val ParseDocumentEnd         = 3
  final val ParseDocumentStartOpt    = 4
  final val ParseNode                = 5
  final val ParseMappingEnd          = 6
  final val ParseMappingEntry        = 7
  final val ParseMappingValue        = 8
  final val ParseMappingSequenceEnd  = 9
  final val ParseMappingEntryOpt     = 10
  final val ParseSequenceEnd         = 11
  final val ParseSequenceEntry       = 12
  final val ParseSequenceEntryOpt    = 13
  final val ParseFlowMappingEnd      = 14
  final val ParseFlowMappingEntryOpt = 15
  final val ParseFlowMappingValue    = 16
  final val ParseFlowMappingComma    = 17
  final val ParseFlowSeqEnd          = 18
  final val ParseFlowSeqEntryOpt     = 19
  final val ParseFlowSeqPairKey      = 20
  final val ParseFlowSeqPairValue    = 21
  final val ParseFlowSeqComma        = 22
  final val ParseFlowSeqPairEnd      = 23

  /** The productions still to be parsed; the next one is on top. */
  final class Stack {
    private[this] var items = new Array[Int](32)
    private[this] var size  = 0

    def nonEmpty: Boolean = size > 0

    def push(production: Int): Unit = {
      if (size == items.length) items = java.util.Arrays.copyOf(items, size << 1)
      items(size) = production
      size += 1
    }

    def pop(): Int = {
      size -= 1
      items(size)
    }
  }
}

/**
 * Parser takes a stream of [[Token]]s and produces a series of serialization [[Event]]s. Parsing can fail due to ill-formed input.
 * 
 * ParserImpl is using following productions:
 * 
 * ParseStreamStart              ::= (stream_start) ParseDocumentStart ParseDocumentStartOpt ParseStreamEnd
 * ParseStreamEnd                ::= (stream_end)
 *         
 * ParseDocumentStart            ::= (document_start) ParseNode ParseDocumentEnd
 * ParseDocumentEnd              ::= (document_end)
 * ParseDocumentStartOpt         ::= epsilon | ParseDocumentStart ParseDocumentStartOpt
 * 
 * ParseNode(indentLess=false)   ::= ParseMappingStart | ParseFlowMappingStart |
 *                                   ParseSequenceStart(indentLess) | ParseFlowSeqStart | ParseScalar
 * ParseScalar                   ::= scalar
 * 
 * ParseMappingStart             ::= mapping_start ParseMappingEntry ParseMappingEnd
 * ParseMappingEnd               ::= mapping_end
 * ParseMappingEntry             ::= (epsilon | mapping_key ParseNode(true)) ParseMappingValue ParseMappingEntryOpt
 * ParseMappingValue             ::= epsilon | mapping_value ParseNode(true)
 * ParseMappingEntryOpt          ::= epsilon | ParseMappingEntry
 * 
 * 
 * ParseSequenceStart(indentLess)::= (seq_start) ParseSequenceEntry ParseSequenceEnd(indentLess)
 * ParseSequenceEnd(indentLess)  ::= (seq_end)
 * ParseSequenceEntry            ::= seq_value ParseNode ParseSequenceEntryOpt
 * ParseSequenceEntryOpt         ::= epsilon | ParseSequenceEntry
 * 
 * ParseFlowNode                 ::= ParseFlowMappingStart | ParseFlowSeqStart | ParseScalar 
 * 
 * ParseFlowMappingStart         ::= flow_mapping_start ParseFlowMappingEntryOpt ParseFlowMappingEnd
 * ParseFlowMappingEnd           ::= flow_mapping_end
 * ParseFlowMappingEntryOpt      ::= epsilon | ParseFlowKey ParseFlowValue ParseFlowMappingComma
 * ParseFlowMappingComma         ::= epsilon | comma ParseFlowMappingEntryOpt
 * 
 * ParseFlowKey                  ::= epsilon | mapping_key ParseFlowNode | ParseFlowNode
 * ParseFlowValue                ::= epsilon | mapping_value ParseFlowNode
 * 
 * ParseFlowSeqStart             ::= flow_seq_start ParseFlowSeqEntryOpt ParseFlowSeqEnd
 * ParseFlowSeqEnd               ::= flow_seq_end
 * ParseFlowSeqEntryOpt          ::= epsilon | (ParseFlowNode | ParseFlowSeqPair) ParseFlowSeqComma
 * ParseFlowSeqComma             ::= epsilon | comma ParseFlowSeqEntryOpt
 * 
 * ParseFlowSeqPair              ::= ParseFlowKey ParseFlowValue, with a mapping_key or a mapping_value
 * 
*/
final class ParserImpl private (in: Tokenizer, maxDepth: Int, comments: Boolean) extends Parser {
  import Production._

  private val productions = new Production.Stack
  productions.push(ParseStreamStart)

  // Primary ('!') and secondary ('!!') tags, if not overwritten by tag directive, have some predefined defaults
  private val defaultDirectives = Map("!" -> "!", "!!" -> "tag:yaml.org,2002:")
  private val directives        = defaultDirectives.to(mutable.Map)
  // the handles %TAG directives of the current document define: one directive each (6.8.2)
  private val tagHandlesSeen = mutable.Set.empty[String]
  // A document without `---` can only be the first one, or follow a document ended by `...`
  private var documents = 0

  /** How many documents the parser has started so far. */
  def documentCount: Int        = documents
  private var lastEndedExplicit = false
  // directives were read and the `---` they need has not come yet; `%YAML` once per document
  private var directivesPending = false
  private var yamlDirectiveSeen = false

  // open collections
  private var depth = 0

  // comment events waiting to be handed out, and then the event they precede (comments on only)
  private val queued = new mutable.ArrayDeque[Event]

  private def nextEvent(): Event =
    if (!comments) getNextEventImpl()
    else if (queued.nonEmpty) queued.removeHead()
    else {
      val event = getNextEventImpl()
      // the comments located before the event come first
      val before = in.takeCommentsBefore(event.pos match {
        case Some(range) => range.start.offset
        case None        => Int.MaxValue
      })
      if (before eq Nil) event
      else {
        before.foreach { c =>
          queued.append(
            new Event(
              if (c.blank) EventKind.BlankLine
              else new EventKind.Comment(c.text, c.inline, c.column),
              None
            )
          )
        }
        queued.append(event)
        queued.removeHead()
      }
    }

  // the start event of a collection
  private def openCollection(start: EventKind, range: Range): Event = {
    depth += 1
    if (depth > maxDepth) throw ScannerError.from(range, NestingLimit.message(maxDepth))
    Event(start, range)
  }

  private def endCollection(end: EventKind, range: Range): Event = {
    depth -= 1
    Event(end, range)
  }

  // takes the next token, of which only the range is still needed
  private def takeRange(): Range = {
    val range = in.headRange
    in.skipToken()
    range
  }

  private def expected(what: TokenKind): ParseError = ParseError.from(what, in.peekTokenUnsafe())
  private def expected(what: String): ParseError    = ParseError.from(what, in.peekTokenUnsafe())

  def getEvents(): Either[YamlError, List[Event]] =
    try {
      val events = new mutable.ListBuffer[Event]
      while (productions.nonEmpty || queued.nonEmpty) events.append(nextEvent())
      new Right(events.toList)
    } catch {
      case err: YamlError => new Left(err)
      case NonFatal(e)    => new Left(unexpected(e))
    }

  /** The next event, or null after the last one. Throws a `YamlError` and nothing else. */
  private[yaml] def nextEventOrNull(): Event =
    try if (productions.nonEmpty || queued.nonEmpty) nextEvent() else null
    catch {
      case err: YamlError => throw err
      case NonFatal(e)    => throw unexpected(e)
    }

  override def getNextEvent(): Either[YamlError, Event] =
    try
      new Right({
        if (productions.nonEmpty || queued.nonEmpty) nextEvent()
        else Event.streamEnd
      })
    catch {
      case err: YamlError => new Left(err)
      case NonFatal(e)    => new Left(unexpected(e))
    }

  // Whatever else goes wrong in the scanner or the parser must not escape as an exception.
  private def unexpected(e: Throwable): YamlError =
    new ComposerError(s"Unexpected error while parsing: ${e.getClass.getName}: ${e.getMessage}")

  private def clearDirectives(): Unit = {
    tagHandlesSeen.clear()
    directives.clear()
    directives.addAll(defaultDirectives)
  }

  // Nothing may follow the last document: `[a] ]` is not a document and a stray token.
  private def parseStreamEnd(kind: TokenKind) =
    if (kind eq TokenKind.StreamEnd) {
      if (directivesPending) throw expected(TokenKind.DocumentStart)
      Event(EventKind.StreamEnd, in.headRange)
    } else throw expected(TokenKind.StreamEnd)

  private def parseStreamStart() = {
    productions.push(ParseStreamEnd)
    productions.push(ParseDocumentStartOpt)
    Event(EventKind.StreamStart, in.headRange)
  }

  private def parseDocumentStart(kind: TokenKind) = {
    if (directivesPending && (kind ne TokenKind.DocumentStart)) {
      throw expected(TokenKind.DocumentStart)
    }
    directivesPending = false
    yamlDirectiveSeen = false
    documents += 1
    productions.push(ParseDocumentEnd)
    productions.push(ParseNode)
    val explicit = kind eq TokenKind.DocumentStart
    val range    = in.headRange
    if (explicit) in.skipToken()
    Event(new EventKind.DocumentStart(explicit), range)
  }

  private def parseDocumentStartOpt(kind: TokenKind) = {
    kind match {
      case _: TokenKind.TagDirective | _: TokenKind.Directive
          if documents > 0 && !lastEndedExplicit =>
        // a directive after a document needs the `...` that ends it first
        throw expected(TokenKind.DocumentEnd)
      case td: TokenKind.TagDirective =>
        if (!tagHandlesSeen.add(td.handle.value)) {
          throw expected("A single %TAG directive for each handle")
        }
        directives.update(td.handle.value, td.prefix.value)
        directivesPending = true
        in.skipToken()
        productions.push(ParseDocumentStartOpt) // call self once again
      case d: TokenKind.Directive =>
        if (d.name == "YAML") {
          if (yamlDirectiveSeen) throw expected("A single %YAML directive")
          yamlDirectiveSeen = true
        }
        directivesPending = true
        in.skipToken()
        productions.push(ParseDocumentStartOpt) // call self once again
      case _: TokenKind.DocumentEnd.type => // document end marker without preceding document
        in.skipToken()
        productions.push(ParseDocumentStartOpt) // call self once again
      case _: TokenKind.DocumentStart.type =>
        productions.push(ParseDocumentStartOpt)
        productions.push(ParseDocumentStart)
      case _: TokenKind.MappingStart.type | _: TokenKind.Scalar | _: TokenKind.SequenceStart.type |
          _: TokenKind.FlowMappingStart.type | _: TokenKind.FlowSequenceStart.type |
          _: TokenKind.Anchor | _: TokenKind.Tag =>
        if (documents > 0 && !lastEndedExplicit)
          throw expected(TokenKind.DocumentStart)
        productions.push(ParseDocumentStartOpt)
        productions.push(ParseDocumentStart)
      case _ =>
    }
    getNextEventImpl()
  }

  private def parseDocumentEnd(kind: TokenKind) = {
    clearDirectives()
    lastEndedExplicit = kind eq TokenKind.DocumentEnd
    val explicit = kind eq TokenKind.DocumentEnd
    val range    = in.headRange
    if (explicit) in.skipToken()
    Event(new EventKind.DocumentEnd(explicit), range)
  }

  private def parseMappingEnd(kind: TokenKind) =
    if (kind eq TokenKind.BlockEnd) {
      endCollection(EventKind.MappingEnd, takeRange())
    } else throw expected(TokenKind.BlockEnd)

  private def parseMappingEntry(kind: TokenKind) =
    if (kind eq TokenKind.MappingKey) {
      in.skipToken()
      // the key is any node: only an explicit key (`? `) can be a block collection
      productions.push(ParseMappingEntryOpt)
      productions.push(ParseMappingValue)
      parseMappingEntryNode(in.peekKind())
    } else if (kind eq TokenKind.MappingValue) {
      // an empty key: `: a`
      productions.push(ParseMappingEntryOpt)
      productions.push(ParseMappingValue)
      Event(new EventKind.Scalar(""), in.headRange)
    } else throw expected(TokenKind.MappingKey)

  private def parseMappingValue(kind: TokenKind) =
    if (kind eq TokenKind.MappingValue) {
      in.skipToken()
      parseMappingEntryNode(in.peekKind())
    } else if ((kind eq TokenKind.MappingKey) || (kind eq TokenKind.BlockEnd)) {
      // an explicit key without a value: `? a`
      Event(new EventKind.Scalar(""), in.headRange)
    } else throw expected(TokenKind.MappingValue)

  // The key (after `?`) and the value of a mapping entry may be a block sequence at the
  // indentation of the mapping, which has no start token of its own; an anchor or a tag may come
  // before it.
  private def parseMappingEntryNode(kind: TokenKind) =
    parseNode(kind, indentlessSequence = true)

  private def parseMappingSequenceEnd() =
    endCollection(EventKind.SequenceEnd, in.headRange)

  private def parseMappingEntryOpt(kind: TokenKind) = {
    if ((kind eq TokenKind.MappingKey) || (kind eq TokenKind.MappingValue)) {
      parseMappingEntry(kind)
    } else getNextEventImpl()
  }

  private def parseSequenceEnd(kind: TokenKind) =
    if (kind eq TokenKind.BlockEnd) {
      endCollection(EventKind.SequenceEnd, takeRange())
    } else throw expected(TokenKind.BlockEnd)

  private def parseSequenceEntry(kind: TokenKind) =
    if (kind eq TokenKind.SequenceValue) {
      in.skipToken()
      productions.push(ParseSequenceEntryOpt)
      parseNode(in.peekKind())
    } else throw expected(TokenKind.SequenceValue)

  private def parseSequenceEntryOpt(kind: TokenKind) =
    if (kind eq TokenKind.SequenceValue) parseSequenceEntry(kind)
    else getNextEventImpl()

  private def parseFlowMappingEnd(kind: TokenKind) =
    if (kind eq TokenKind.FlowMappingEnd) {
      endCollection(EventKind.MappingEnd, takeRange())
    } else throw expected(TokenKind.FlowMappingEnd)

  // `kind` starts a node inside a flow collection
  private def startsFlowNode(kind: TokenKind): Boolean =
    kind match {
      case _: TokenKind.Scalar | _: TokenKind.Alias | _: TokenKind.Anchor | _: TokenKind.Tag |
          TokenKind.FlowMappingStart | TokenKind.FlowSequenceStart =>
        true
      case _ => false
    }

  // An entry of a flow mapping: `key: value`, `? key : value`, or one with the key, the value or
  // (after a `?`) both left out.
  private def parseFlowMappingEntryOpt(kind: TokenKind) =
    if (
      (kind eq TokenKind.MappingKey) || (kind eq TokenKind.MappingValue) ||
      startsFlowNode(kind)
    ) {
      productions.push(ParseFlowMappingComma)
      productions.push(ParseFlowMappingValue)
      parseFlowKey(kind)
    } else getNextEventImpl()

  private def parseFlowKey(kind: TokenKind) =
    parseFlowNode(
      if (kind eq TokenKind.MappingKey) {
        in.skipToken()
        in.peekKind()
      } else kind
    )

  // the value of an entry, which may be left out before a `,` or before the end of the collection
  private def parseFlowValue(kind: TokenKind, end: TokenKind) =
    if (kind eq TokenKind.MappingValue) {
      in.skipToken()
      parseFlowNode(in.peekKind())
    } else if ((kind eq TokenKind.Comma) || (kind eq end))
      Event(new EventKind.Scalar(""), in.headRange)
    else throw expected(TokenKind.MappingValue)

  private def parseFlowMappingComma(kind: TokenKind) = {
    if (kind eq TokenKind.Comma) {
      in.skipToken()
      productions.push(ParseFlowMappingEntryOpt)
    }
    getNextEventImpl()
  }

  private def parseFlowSeqEnd(kind: TokenKind) =
    if (kind eq TokenKind.FlowSequenceEnd) {
      endCollection(EventKind.SequenceEnd, takeRange())
    } else throw expected(TokenKind.FlowSequenceEnd)

  // An entry of a flow sequence: a node, or a single pair, which is a mapping of its own.
  private def parseFlowSeqEntryOpt(kind: TokenKind) =
    if ((kind eq TokenKind.MappingKey) || (kind eq TokenKind.MappingValue)) {
      productions.push(ParseFlowSeqComma)
      productions.push(ParseFlowSeqPairEnd)
      productions.push(ParseFlowSeqPairValue)
      productions.push(ParseFlowSeqPairKey)
      openCollection(new EventKind.MappingStart(flow = true), in.headRange)
    } else if (startsFlowNode(kind)) {
      productions.push(ParseFlowSeqComma)
      parseFlowNode(kind)
    } else getNextEventImpl()

  private def parseFlowSeqComma(kind: TokenKind) = {
    if (kind eq TokenKind.Comma) {
      in.skipToken()
      productions.push(ParseFlowSeqEntryOpt)
    }
    getNextEventImpl()
  }

  private def withHeader(metadata: NodeEventMetadata, header: Int): NodeEventMetadata =
    if (header == 0) metadata else metadata.withBlockHeader(header)

  private def parseFlowNode(kind: TokenKind) =
    parseNode(kind, couldParseBlockCollection = false)

  private def parseNode(
      kind: TokenKind,
      couldParseBlockCollection: Boolean = true,
      indentlessSequence: Boolean = false
  ): Event = kind match {
    case _: TokenKind.Anchor | _: TokenKind.Tag =>
      parseNodeWithProperties(kind, couldParseBlockCollection, indentlessSequence)
    case _ =>
      parseContent(kind, NodeEventMetadata.empty, couldParseBlockCollection, indentlessSequence)
  }

  // a node without its anchor and tag, which are in `metadata`
  private def parseContent(
      kind: TokenKind,
      metadata: NodeEventMetadata,
      couldParseBlockCollection: Boolean,
      indentlessSequence: Boolean
  ): Event =
    kind match {
      case a: TokenKind.Alias =>
        checkBareAlias(metadata)
        Event(new EventKind.Alias(new Anchor(a.value)), takeRange())
      case _: TokenKind.MappingStart.type if couldParseBlockCollection =>
        productions.push(ParseMappingEnd)
        productions.push(ParseMappingEntry)
        openCollection(new EventKind.MappingStart(metadata), takeRange())
      case _: TokenKind.SequenceStart.type if couldParseBlockCollection =>
        productions.push(ParseSequenceEnd)
        productions.push(ParseSequenceEntry)
        openCollection(new EventKind.SequenceStart(metadata), takeRange())
      case _: TokenKind.SequenceValue.type if indentlessSequence =>
        productions.push(ParseMappingSequenceEnd)
        productions.push(ParseSequenceEntry)
        openCollection(new EventKind.SequenceStart(metadata), in.headRange)
      case _: TokenKind.FlowMappingStart.type =>
        productions.push(ParseFlowMappingEnd)
        productions.push(ParseFlowMappingEntryOpt)
        openCollection(new EventKind.MappingStart(metadata, flow = true), takeRange())
      case _: TokenKind.FlowSequenceStart.type =>
        productions.push(ParseFlowSeqEnd)
        productions.push(ParseFlowSeqEntryOpt)
        openCollection(new EventKind.SequenceStart(metadata, flow = true), takeRange())
      case s: TokenKind.Scalar =>
        Event(
          new EventKind.Scalar(s.value, s.scalarStyle, withHeader(metadata, s.blockHeader)),
          takeRange()
        )
      case _ =>
        // An empty node keeps whatever tag/anchor the input gave it; the composer
        // resolves an untagged empty plain scalar to null.
        Event(new EventKind.Scalar("", ScalarStyle.Plain, metadata), in.headRange)
    }

  // an alias stands for the anchored node: it cannot have properties of its own (YAML 1.2.2, 7.1)
  private def checkBareAlias(metadata: NodeEventMetadata): Unit = {
    if (metadata.anchor.isDefined) throw expected("Alias cannot have an anchor")
    if (metadata.tag.isDefined) throw expected("Alias cannot have a tag")
  }

  // what a tag resolves to when it is a URI or a local tag
  private def toTag(value: String): Tag =
    if (Tag.coreSchemaValues.contains(value)) new CoreSchemaTag(value) else new CustomTag(value)

  // a node that starts with an anchor or a tag
  private def parseNodeWithProperties(
      first: TokenKind,
      couldParseBlockCollection: Boolean,
      indentlessSequence: Boolean
  ): Event = {
    var kind     = first
    var metadata = NodeEventMetadata.empty
    var more     = true
    while (more) kind match {
      case a: TokenKind.Anchor =>
        if (metadata.anchor.isDefined) throw expected("A node cannot have two anchors")
        metadata = metadata.withAnchor(new Anchor(a.value))
        in.skipToken()
        kind = in.peekKind()
      case t: TokenKind.Tag =>
        if (metadata.tag.isDefined) throw expected("A node cannot have two tags")
        metadata = metadata.withTag(resolveTag(t.value))
        in.skipToken()
        kind = in.peekKind()
      case _ => more = false
    }
    parseContent(kind, metadata, couldParseBlockCollection, indentlessSequence)
  }

  private def resolveTag(tag: TagValue): Tag = tag match {
    // resolved by the composer; the events keep it, as test.event does
    case _: TagValue.NonSpecific.type => ParserImpl.nonSpecificTag
    case v: TagValue.Verbatim         => toTag(v.value)
    case s: TagValue.Shorthand =>
      val handleKey = s.handle.value
      directives.get(handleKey) match {
        case Some(prefix) => toTag(prefix.concat(s.rest))
        case _ => throw ParseError.NoRegisteredTagDirective(handleKey, in.peekTokenUnsafe())
      }
  }

  private def getNextEventImpl(): Event = {
    val kind = in.peekKind()
    (productions.pop(): @switch) match {
      case ParseStreamStart         => parseStreamStart()
      case ParseStreamEnd           => parseStreamEnd(kind)
      case ParseDocumentStart       => parseDocumentStart(kind)
      case ParseDocumentEnd         => parseDocumentEnd(kind)
      case ParseDocumentStartOpt    => parseDocumentStartOpt(kind)
      case ParseNode                => parseNode(kind)
      case ParseMappingEnd          => parseMappingEnd(kind)
      case ParseMappingEntry        => parseMappingEntry(kind)
      case ParseMappingValue        => parseMappingValue(kind)
      case ParseMappingSequenceEnd  => parseMappingSequenceEnd()
      case ParseMappingEntryOpt     => parseMappingEntryOpt(kind)
      case ParseSequenceEnd         => parseSequenceEnd(kind)
      case ParseSequenceEntry       => parseSequenceEntry(kind)
      case ParseSequenceEntryOpt    => parseSequenceEntryOpt(kind)
      case ParseFlowMappingEnd      => parseFlowMappingEnd(kind)
      case ParseFlowMappingEntryOpt => parseFlowMappingEntryOpt(kind)
      case ParseFlowMappingComma    => parseFlowMappingComma(kind)
      case ParseFlowMappingValue    => parseFlowValue(kind, TokenKind.FlowMappingEnd)
      case ParseFlowSeqEnd          => parseFlowSeqEnd(kind)
      case ParseFlowSeqEntryOpt     => parseFlowSeqEntryOpt(kind)
      case ParseFlowSeqComma        => parseFlowSeqComma(kind)
      case ParseFlowSeqPairKey      => parseFlowKey(kind)
      case ParseFlowSeqPairValue    => parseFlowValue(kind, TokenKind.FlowSequenceEnd)
      case ParseFlowSeqPairEnd      => endCollection(EventKind.MappingEnd, in.headRange)
    }
  }
}

object ParserImpl {
  private val nonSpecificTag: Tag = new CustomTag("!")

  def apply(in: Tokenizer): ParserImpl =
    new ParserImpl(in, ParseSettings.default.maxNestingDepth, false)
  def apply(in: Tokenizer, settings: ParseSettings): ParserImpl =
    new ParserImpl(in, settings.maxNestingDepth, settings.comments)
}
