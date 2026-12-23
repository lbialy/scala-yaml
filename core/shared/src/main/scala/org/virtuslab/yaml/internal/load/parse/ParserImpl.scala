package org.virtuslab.yaml.internal.load.parse

import scala.collection.mutable
import scala.util.control.NonFatal
import org.virtuslab.yaml.{ComposerError, ParseSettings, ScannerError}
import org.virtuslab.yaml.internal.load.NestingLimit
import org.virtuslab.yaml.{CoreSchemaTag, CustomTag, ParseError, Tag, YamlError}
import org.virtuslab.yaml.internal.load.TagValue
import org.virtuslab.yaml.internal.load.reader.Tokenizer
import org.virtuslab.yaml.internal.load.reader.token.ScalarStyle
import org.virtuslab.yaml.internal.load.reader.token.Token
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

  // a collection starts at `token`
  private def openCollection(token: Token): Unit = {
    depth += 1
    if (depth > maxDepth) throw ScannerError.from(token.range, NestingLimit.message(maxDepth))
  }

  private def endCollection(kind: EventKind, token: Token): Event = {
    depth -= 1
    Event(kind, token.range)
  }

  def getEvents(): Either[YamlError, List[Event]] =
    try {
      val events = new mutable.ListBuffer[Event]
      while (productions.nonEmpty || queued.nonEmpty) events.append(nextEvent())
      new Right(events.toList)
    } catch {
      case err: YamlError => new Left(err)
      case NonFatal(e)    => new Left(unexpected(e))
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
  private def parseStreamEnd(token: Token) =
    if (token.kind eq TokenKind.StreamEnd) {
      if (directivesPending) throw ParseError.from(TokenKind.DocumentStart, token)
      Event(EventKind.StreamEnd, token.range)
    } else throw ParseError.from(TokenKind.StreamEnd, token)

  private def parseStreamStart(token: Token) = {
    productions.push(ParseStreamEnd)
    productions.push(ParseDocumentStartOpt)
    Event(EventKind.StreamStart, token.range)
  }

  private def parseDocumentStart(token: Token) = {
    if (directivesPending && (token.kind ne TokenKind.DocumentStart)) {
      throw ParseError.from(TokenKind.DocumentStart, token)
    }
    directivesPending = false
    yamlDirectiveSeen = false
    documents += 1
    productions.push(ParseDocumentEnd)
    productions.push(ParseNode)
    Event(
      new EventKind.DocumentStart(explicit = {
        (token.kind eq TokenKind.DocumentStart) && {
          in.popToken()
          true
        }
      }),
      token.range
    )
  }

  private def parseDocumentStartOpt(token: Token) = {
    token.kind match {
      case _: TokenKind.TagDirective | _: TokenKind.Directive
          if documents > 0 && !lastEndedExplicit =>
        // a directive after a document needs the `...` that ends it first
        throw ParseError.from(TokenKind.DocumentEnd, token)
      case td: TokenKind.TagDirective =>
        if (!tagHandlesSeen.add(td.handle.value)) {
          throw ParseError.from("A single %TAG directive for each handle", token)
        }
        directives.update(td.handle.value, td.prefix.value)
        directivesPending = true
        in.popToken()
        productions.push(ParseDocumentStartOpt) // call self once again
      case d: TokenKind.Directive =>
        if (d.name == "YAML") {
          if (yamlDirectiveSeen) throw ParseError.from("A single %YAML directive", token)
          yamlDirectiveSeen = true
        }
        directivesPending = true
        in.popToken()
        productions.push(ParseDocumentStartOpt) // call self once again
      case _: TokenKind.DocumentEnd.type => // document end marker without preceding document
        in.popToken()
        productions.push(ParseDocumentStartOpt) // call self once again
      case _: TokenKind.DocumentStart.type =>
        productions.push(ParseDocumentStartOpt)
        productions.push(ParseDocumentStart)
      case _: TokenKind.MappingStart.type | _: TokenKind.Scalar | _: TokenKind.SequenceStart.type |
          _: TokenKind.FlowMappingStart.type | _: TokenKind.FlowSequenceStart.type |
          _: TokenKind.Anchor | _: TokenKind.Tag =>
        if (documents > 0 && !lastEndedExplicit)
          throw ParseError.from(TokenKind.DocumentStart, token)
        productions.push(ParseDocumentStartOpt)
        productions.push(ParseDocumentStart)
      case _ =>
    }
    getNextEventImpl()
  }

  private def parseDocumentEnd(token: Token) = {
    clearDirectives()
    lastEndedExplicit = token.kind eq TokenKind.DocumentEnd
    Event(
      EventKind.DocumentEnd(explicit = {
        (token.kind eq TokenKind.DocumentEnd) && {
          in.popToken()
          true
        }
      }),
      token.range
    )
  }

  private def parseMappingEnd(token: Token) =
    if (token.kind eq TokenKind.BlockEnd) {
      in.popToken()
      endCollection(EventKind.MappingEnd, token)
    } else throw ParseError.from(TokenKind.BlockEnd, token)

  private def parseMappingEntry(token: Token) =
    if (token.kind eq TokenKind.MappingKey) {
      in.popToken()
      // the key is any node: only an explicit key (`? `) can be a block collection
      productions.push(ParseMappingEntryOpt)
      productions.push(ParseMappingValue)
      parseMappingEntryNode(in.peekTokenUnsafe())
    } else if (token.kind eq TokenKind.MappingValue) {
      // an empty key: `: a`
      productions.push(ParseMappingEntryOpt)
      productions.push(ParseMappingValue)
      Event(new EventKind.Scalar(""), token.range)
    } else throw ParseError.from(TokenKind.MappingKey, token)

  private def parseMappingValue(token: Token) =
    if (token.kind eq TokenKind.MappingValue) {
      in.popToken()
      parseMappingEntryNode(in.peekTokenUnsafe())
    } else if ((token.kind eq TokenKind.MappingKey) || (token.kind eq TokenKind.BlockEnd)) {
      // an explicit key without a value: `? a`
      Event(new EventKind.Scalar(""), token.range)
    } else throw ParseError.from(TokenKind.MappingValue, token)

  // The key (after `?`) and the value of a mapping entry may be a block sequence at the
  // indentation of the mapping, which has no start token of its own; an anchor or a tag may come
  // before it.
  private def parseMappingEntryNode(token: Token) =
    parseNode(token, indentlessSequence = true)

  private def parseMappingSequenceEnd(token: Token) =
    endCollection(EventKind.SequenceEnd, token)

  private def parseMappingEntryOpt(token: Token) = {
    if ((token.kind eq TokenKind.MappingKey) || (token.kind eq TokenKind.MappingValue)) {
      parseMappingEntry(token)
    } else getNextEventImpl()
  }

  private def parseSequenceEnd(token: Token) =
    if (token.kind eq TokenKind.BlockEnd) {
      in.popToken()
      endCollection(EventKind.SequenceEnd, token)
    } else throw ParseError.from(TokenKind.BlockEnd, token)

  private def parseSequenceEntry(token: Token) =
    if (token.kind eq TokenKind.SequenceValue) {
      in.popToken()
      productions.push(ParseSequenceEntryOpt)
      parseNode(in.peekTokenUnsafe())
    } else throw ParseError.from(TokenKind.SequenceValue, token)

  private def parseSequenceEntryOpt(token: Token) =
    if (token.kind eq TokenKind.SequenceValue) parseSequenceEntry(token)
    else getNextEventImpl()

  private def parseFlowMappingEnd(token: Token) =
    if (token.kind eq TokenKind.FlowMappingEnd) {
      in.popToken()
      endCollection(EventKind.MappingEnd, token)
    } else throw ParseError.from(TokenKind.FlowMappingEnd, token)

  // `token` starts a node inside a flow collection
  private def startsFlowNode(token: Token): Boolean =
    token.kind match {
      case _: TokenKind.Scalar | _: TokenKind.Alias | _: TokenKind.Anchor | _: TokenKind.Tag |
          TokenKind.FlowMappingStart | TokenKind.FlowSequenceStart =>
        true
      case _ => false
    }

  // An entry of a flow mapping: `key: value`, `? key : value`, or one with the key, the value or
  // (after a `?`) both left out.
  private def parseFlowMappingEntryOpt(token: Token) =
    if (
      (token.kind eq TokenKind.MappingKey) || (token.kind eq TokenKind.MappingValue) ||
      startsFlowNode(token)
    ) {
      productions.push(ParseFlowMappingComma)
      productions.push(ParseFlowMappingValue)
      parseFlowKey(token)
    } else getNextEventImpl()

  private def parseFlowKey(token: Token) =
    parseFlowNode(
      if (token.kind eq TokenKind.MappingKey) {
        in.popToken()
        in.peekTokenUnsafe()
      } else token
    )

  // the value of an entry, which may be left out before a `,` or before the end of the collection
  private def parseFlowValue(token: Token, end: TokenKind) =
    if (token.kind eq TokenKind.MappingValue) {
      in.popToken()
      parseFlowNode(in.peekTokenUnsafe())
    } else if ((token.kind eq TokenKind.Comma) || (token.kind eq end))
      Event(new EventKind.Scalar(""), token.range)
    else throw ParseError.from(TokenKind.MappingValue, token)

  private def parseFlowMappingComma(token: Token) = {
    if (token.kind eq TokenKind.Comma) {
      in.popToken()
      productions.push(ParseFlowMappingEntryOpt)
    }
    getNextEventImpl()
  }

  private def parseFlowSeqEnd(token: Token) =
    if (token.kind eq TokenKind.FlowSequenceEnd) {
      in.popToken()
      endCollection(EventKind.SequenceEnd, token)
    } else throw ParseError.from(TokenKind.FlowSequenceEnd, token)

  // An entry of a flow sequence: a node, or a single pair, which is a mapping of its own.
  private def parseFlowSeqEntryOpt(token: Token) =
    if ((token.kind eq TokenKind.MappingKey) || (token.kind eq TokenKind.MappingValue)) {
      productions.push(ParseFlowSeqComma)
      productions.push(ParseFlowSeqPairEnd)
      productions.push(ParseFlowSeqPairValue)
      productions.push(ParseFlowSeqPairKey)
      openCollection(token)
      Event(new EventKind.MappingStart(flow = true), token.range)
    } else if (startsFlowNode(token)) {
      productions.push(ParseFlowSeqComma)
      parseFlowNode(token)
    } else getNextEventImpl()

  private def parseFlowSeqComma(token: Token) = {
    if (token.kind eq TokenKind.Comma) {
      in.popToken()
      productions.push(ParseFlowSeqEntryOpt)
    }
    getNextEventImpl()
  }

  private def withHeader(metadata: NodeEventMetadata, header: Int): NodeEventMetadata =
    if (header == 0) metadata else metadata.withBlockHeader(header)

  private def parseFlowNode(token: Token) =
    parseNode(token, couldParseBlockCollection = false)

  private def parseNode(
      token: Token,
      couldParseBlockCollection: Boolean = true,
      indentlessSequence: Boolean = false
  ): Event = token.kind match {
    case _: TokenKind.Anchor | _: TokenKind.Tag =>
      parseNodeWithProperties(token, couldParseBlockCollection, indentlessSequence)
    case _ =>
      parseContent(token, NodeEventMetadata.empty, couldParseBlockCollection, indentlessSequence)
  }

  // a node without its anchor and tag, which are in `metadata`
  private def parseContent(
      nextToken: Token,
      metadata: NodeEventMetadata,
      couldParseBlockCollection: Boolean,
      indentlessSequence: Boolean
  ): Event =
    nextToken.kind match {
      case a: TokenKind.Alias =>
        checkBareAlias(metadata, nextToken)
        in.popToken()
        Event(new EventKind.Alias(new Anchor(a.value)), nextToken.range)
      case _: TokenKind.MappingStart.type if couldParseBlockCollection =>
        in.popToken()
        productions.push(ParseMappingEnd)
        productions.push(ParseMappingEntry)
        openCollection(nextToken)
        Event(new EventKind.MappingStart(metadata), nextToken.range)
      case _: TokenKind.SequenceStart.type if couldParseBlockCollection =>
        in.popToken()
        productions.push(ParseSequenceEnd)
        productions.push(ParseSequenceEntry)
        openCollection(nextToken)
        Event(new EventKind.SequenceStart(metadata), nextToken.range)
      case _: TokenKind.SequenceValue.type if indentlessSequence =>
        productions.push(ParseMappingSequenceEnd)
        productions.push(ParseSequenceEntry)
        openCollection(nextToken)
        Event(new EventKind.SequenceStart(metadata), nextToken.range)
      case _: TokenKind.FlowMappingStart.type =>
        in.popToken()
        productions.push(ParseFlowMappingEnd)
        productions.push(ParseFlowMappingEntryOpt)
        openCollection(nextToken)
        Event(new EventKind.MappingStart(metadata, flow = true), nextToken.range)
      case _: TokenKind.FlowSequenceStart.type =>
        in.popToken()
        productions.push(ParseFlowSeqEnd)
        productions.push(ParseFlowSeqEntryOpt)
        openCollection(nextToken)
        Event(new EventKind.SequenceStart(metadata, flow = true), nextToken.range)
      case s: TokenKind.Scalar =>
        in.popToken()
        Event(
          new EventKind.Scalar(s.value, s.scalarStyle, withHeader(metadata, s.blockHeader)),
          nextToken.range
        )
      case _ =>
        // An empty node keeps whatever tag/anchor the input gave it; the composer
        // resolves an untagged empty plain scalar to null.
        Event(new EventKind.Scalar("", ScalarStyle.Plain, metadata), nextToken.range)
    }

  // an alias stands for the anchored node: it cannot have properties of its own (YAML 1.2.2, 7.1)
  private def checkBareAlias(metadata: NodeEventMetadata, token: Token): Unit = {
    if (metadata.anchor.isDefined) throw ParseError.from("Alias cannot have an anchor", token)
    if (metadata.tag.isDefined) throw ParseError.from("Alias cannot have a tag", token)
  }

  // what a tag resolves to when it is a URI or a local tag
  private def toTag(value: String): Tag =
    if (Tag.coreSchemaValues.contains(value)) new CoreSchemaTag(value) else new CustomTag(value)

  // a node that starts with an anchor or a tag
  private def parseNodeWithProperties(
      first: Token,
      couldParseBlockCollection: Boolean,
      indentlessSequence: Boolean
  ): Event = {
    var token    = first
    var metadata = NodeEventMetadata.empty
    var more     = true
    while (more) token.kind match {
      case a: TokenKind.Anchor =>
        if (metadata.anchor.isDefined)
          throw ParseError.from("A node cannot have two anchors", token)
        in.popToken()
        metadata = metadata.withAnchor(new Anchor(a.value))
        token = in.peekTokenUnsafe()
      case t: TokenKind.Tag =>
        if (metadata.tag.isDefined) throw ParseError.from("A node cannot have two tags", token)
        in.popToken()
        metadata = metadata.withTag(resolveTag(t.value, token))
        token = in.peekTokenUnsafe()
      case _ => more = false
    }
    parseContent(token, metadata, couldParseBlockCollection, indentlessSequence)
  }

  private def resolveTag(tag: TagValue, token: Token): Tag = tag match {
    // resolved by the composer; the events keep it, as test.event does
    case _: TagValue.NonSpecific.type => ParserImpl.nonSpecificTag
    case v: TagValue.Verbatim         => toTag(v.value)
    case s: TagValue.Shorthand =>
      val handleKey = s.handle.value
      directives.get(handleKey) match {
        case Some(prefix) => toTag(prefix.concat(s.rest))
        case _            => throw ParseError.NoRegisteredTagDirective(handleKey, token)
      }
  }

  private def getNextEventImpl(): Event = {
    val token = in.peekTokenUnsafe()
    (productions.pop(): @switch) match {
      case ParseStreamStart         => parseStreamStart(token)
      case ParseStreamEnd           => parseStreamEnd(token)
      case ParseDocumentStart       => parseDocumentStart(token)
      case ParseDocumentEnd         => parseDocumentEnd(token)
      case ParseDocumentStartOpt    => parseDocumentStartOpt(token)
      case ParseNode                => parseNode(token)
      case ParseMappingEnd          => parseMappingEnd(token)
      case ParseMappingEntry        => parseMappingEntry(token)
      case ParseMappingValue        => parseMappingValue(token)
      case ParseMappingSequenceEnd  => parseMappingSequenceEnd(token)
      case ParseMappingEntryOpt     => parseMappingEntryOpt(token)
      case ParseSequenceEnd         => parseSequenceEnd(token)
      case ParseSequenceEntry       => parseSequenceEntry(token)
      case ParseSequenceEntryOpt    => parseSequenceEntryOpt(token)
      case ParseFlowMappingEnd      => parseFlowMappingEnd(token)
      case ParseFlowMappingEntryOpt => parseFlowMappingEntryOpt(token)
      case ParseFlowMappingComma    => parseFlowMappingComma(token)
      case ParseFlowMappingValue    => parseFlowValue(token, TokenKind.FlowMappingEnd)
      case ParseFlowSeqEnd          => parseFlowSeqEnd(token)
      case ParseFlowSeqEntryOpt     => parseFlowSeqEntryOpt(token)
      case ParseFlowSeqComma        => parseFlowSeqComma(token)
      case ParseFlowSeqPairKey      => parseFlowKey(token)
      case ParseFlowSeqPairValue    => parseFlowValue(token, TokenKind.FlowSequenceEnd)
      case ParseFlowSeqPairEnd      => endCollection(EventKind.MappingEnd, token)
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
