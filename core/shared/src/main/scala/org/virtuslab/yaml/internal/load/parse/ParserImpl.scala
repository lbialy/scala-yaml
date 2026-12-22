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

import scala.annotation.tailrec

private sealed abstract class Production
private object Production {
  case object ParseStreamStart      extends Production
  case object ParseStreamEnd        extends Production
  case object ParseDocumentStart    extends Production
  case object ParseDocumentEnd      extends Production
  case object ParseDocumentStartOpt extends Production

  case object ParseNode   extends Production
  case object ParseScalar extends Production

  case object ParseMappingEnd         extends Production
  case object ParseMappingEntry       extends Production
  case object ParseMappingValue       extends Production
  case object ParseMappingEntryNode   extends Production
  case object ParseMappingSequenceEnd extends Production
  case object ParseMappingEntryOpt    extends Production

  case object ParseSequenceEnd      extends Production
  case object ParseSequenceEntry    extends Production
  case object ParseSequenceEntryOpt extends Production

  case object ParseFlowNode extends Production

  case object ParseFlowMappingEnd      extends Production
  case object ParseFlowMappingEntry    extends Production
  case object ParseFlowMappingEntryOpt extends Production
  case object ParseFlowMappingComma    extends Production

  case object ParseFlowSeqEnd       extends Production
  case object ParseFlowSeqEntry     extends Production
  case object ParseFlowSeqEntryOpt  extends Production
  case object ParseFlowSeqPairKey   extends Production
  case object ParseFlowSeqPairValue extends Production
  case object ParseFlowSeqComma     extends Production

  case class ReturnEvent(produceEvent: Token => Event) extends Production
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
 * ParseMappingEntry             ::= mapping_key ParseNode(true) ParseMappingValue ParseMappingEntryOpt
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
 * ParseFlowMappingEntry         ::= mapping_key ParseScalar ParseMappingValue 
 * ParseFlowMappingEntryOpt      ::= epsilon | ParseFlowMappingEntry
 * ParseFlowMappingComma         ::= epsilon | comma ParseFlowMappingEntryOpt
 * 
 * ParseFlowSeqStart             ::= flow_seq_start ParseFlowSeqEntryOpt ParseFlowSeqEnd
 * ParseFlowSeqEnd               ::= flow_seq_end
 * ParseFlowSeqEntry             ::= (ParseFlowNode | ParseFlowPairKey) ParseFlowSeqComma
 * ParseFlowSeqEntryOpt          ::= epsilon | ParseFlowSeqEntry
 * ParseFlowSeqComma             ::= epsilon | comma ParseFlowSeqEntryOpt
 * 
 * 
 * ParseFlowPairKey              ::= mapping_key ParseFlowNode ParseFlowPairValue
 * ParseFlowPairValue            ::= mapping_value ParseFlowNode
 * 
*/
final class ParserImpl private (in: Tokenizer, maxDepth: Int, comments: Boolean) extends Parser {
  import Production._

  private val productions = mutable.ArrayDeque[Production](ParseStreamStart)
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

  // open collections, counted on the events handed out
  private var depth = 0

  // comment events waiting to be handed out, and then the event they precede (comments on only)
  private val queued = new mutable.ArrayDeque[Event]

  private def nextEvent(): Event =
    if (!comments) checkedEvent()
    else if (queued.nonEmpty) queued.removeHead()
    else {
      val event = checkedEvent()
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

  private def checkedEvent(): Event = {
    val event = getNextEventImpl()
    event.kind match {
      case _: EventKind.SequenceStart | _: EventKind.MappingStart =>
        depth += 1
        if (depth > maxDepth) {
          throw ScannerError.from(
            event.pos.getOrElse(in.peekTokenUnsafe().range),
            NestingLimit.message(maxDepth)
          )
        }
      case _: EventKind.SequenceEnd.type | _: EventKind.MappingEnd.type => depth -= 1
      case _                                                            =>
    }
    event
  }

  def getEvents(): Either[YamlError, List[Event]] =
    try {
      val events = new mutable.ListBuffer[Event]
      while (productions.length > 0 || queued.nonEmpty) events.append(nextEvent())
      new Right(events.toList)
    } catch {
      case err: YamlError => new Left(err)
      case NonFatal(e)    => new Left(unexpected(e))
    }

  override def getNextEvent(): Either[YamlError, Event] =
    try
      new Right({
        if (productions.length > 0 || queued.nonEmpty) nextEvent()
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
    productions.prepend(ParseStreamEnd).prepend(ParseDocumentStartOpt)
    Event(EventKind.StreamStart, token.range)
  }

  private def parseDocumentStart(token: Token) = {
    if (directivesPending && (token.kind ne TokenKind.DocumentStart)) {
      throw ParseError.from(TokenKind.DocumentStart, token)
    }
    directivesPending = false
    yamlDirectiveSeen = false
    documents += 1
    productions.prepend(ParseDocumentEnd).prepend(ParseNode)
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
        productions.prepend(ParseDocumentStartOpt) // call self once again
      case d: TokenKind.Directive =>
        if (d.name == "YAML") {
          if (yamlDirectiveSeen) throw ParseError.from("A single %YAML directive", token)
          yamlDirectiveSeen = true
        }
        directivesPending = true
        in.popToken()
        productions.prepend(ParseDocumentStartOpt) // call self once again
      case _: TokenKind.DocumentEnd.type => // document end marker without preceding document
        in.popToken()
        productions.prepend(ParseDocumentStartOpt) // call self once again
      case _: TokenKind.DocumentStart.type =>
        productions.prepend(ParseDocumentStartOpt).prepend(ParseDocumentStart)
      case _: TokenKind.MappingStart.type | _: TokenKind.Scalar | _: TokenKind.SequenceStart.type |
          _: TokenKind.FlowMappingStart.type | _: TokenKind.FlowSequenceStart.type |
          _: TokenKind.Anchor | _: TokenKind.Tag =>
        if (documents > 0 && !lastEndedExplicit)
          throw ParseError.from(TokenKind.DocumentStart, token)
        productions.prepend(ParseDocumentStartOpt).prepend(ParseDocumentStart)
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
      Event(EventKind.MappingEnd, token.range)
    } else throw ParseError.from(TokenKind.BlockEnd, token)

  private def parseMappingEntry(token: Token) =
    if (token.kind eq TokenKind.MappingKey) {
      in.popToken()
      // the key is any node: only an explicit key (`? `) can be a block collection
      productions
        .prepend(ParseMappingEntryOpt)
        .prepend(ParseMappingValue)
        .prepend(ParseMappingEntryNode)
      getNextEventImpl()
    } else throw ParseError.from(TokenKind.MappingKey, token)

  private def parseMappingValue(token: Token) =
    if (token.kind eq TokenKind.MappingValue) {
      in.popToken()
      productions.prepend(ParseMappingEntryNode)
      getNextEventImpl()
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
    Event(EventKind.SequenceEnd, token.range)

  private def parseMappingEntryOpt(token: Token) = {
    if (token.kind eq TokenKind.MappingKey) productions.prepend(ParseMappingEntry)
    getNextEventImpl()
  }

  private def parseSequenceEnd(token: Token) =
    if (token.kind eq TokenKind.BlockEnd) {
      in.popToken()
      Event(EventKind.SequenceEnd, token.range)
    } else throw ParseError.from(TokenKind.BlockEnd, token)

  private def parseSequenceEntry(token: Token) =
    if (token.kind eq TokenKind.SequenceValue) {
      in.popToken()
      productions.prepend(ParseSequenceEntryOpt).prepend(ParseNode)
      getNextEventImpl()
    } else throw ParseError.from(TokenKind.SequenceValue, token)

  private def parseSequenceEntryOpt(token: Token) = {
    if (token.kind eq TokenKind.SequenceValue) productions.prepend(ParseSequenceEntry)
    getNextEventImpl()
  }

  private def parseFlowMappingEnd(token: Token) =
    if (token.kind eq TokenKind.FlowMappingEnd) {
      in.popToken()
      Event(EventKind.MappingEnd, token.range)
    } else throw ParseError.from(TokenKind.FlowMappingEnd, token)

  private def parseFlowMappingEntry(token: Token) = {
    if (token.kind eq TokenKind.MappingKey) {
      in.popToken()
      productions.prepend(ParseFlowMappingComma).prepend(ParseMappingValue).prepend(ParseScalar)
    }
    getNextEventImpl()
  }

  private def parseFlowMappingEntryOpt(token: Token) =
    token.kind match {
      case _: TokenKind.Scalar | _: TokenKind.Anchor | _: TokenKind.Tag | _: TokenKind.Alias =>
        productions
          .prepend(ParseFlowMappingEntry)
          .prepend(ParseFlowMappingComma)
          .prepend(ParseFlowNode)
        parseFlowNode(token)
      case k =>
        if (k eq TokenKind.MappingKey) { // flow mapping start right after flow mapping start{>>{
          productions.prepend(ParseFlowMappingEntry)
        } else if (
          (k eq TokenKind.FlowMappingStart) || // flow sequence start right after flow mapping start{>>[
          (k eq TokenKind.FlowSequenceStart)
        ) {
          productions.prepend(ParseFlowNode)
        }
        getNextEventImpl()
    }

  private def parseFlowMappingComma(token: Token) = {
    if (token.kind eq TokenKind.Comma) {
      in.popToken()
      productions.prepend(ParseFlowMappingEntryOpt)
    }
    getNextEventImpl()
  }

  private def parseFlowSeqEnd(token: Token) =
    if (token.kind eq TokenKind.FlowSequenceEnd) {
      in.popToken()
      Event(EventKind.SequenceEnd, token.range)
    } else throw ParseError.from(TokenKind.FlowSequenceEnd, token)

  private def parseFlowSeqEntry(token: Token) = {
    productions.prepend(ParseFlowSeqComma)
    if (token.kind eq TokenKind.MappingKey) {
      productions.prepend(ParseFlowSeqPairKey)
      Event(new EventKind.MappingStart(flow = true), token.range)
    } else {
      productions.prepend(ParseFlowNode)
      getNextEventImpl()
    }
  }

  private def parseFlowSeqEntryOpt(token: Token) = {
    token.kind match {
      case _: TokenKind.FlowMappingStart.type | _: TokenKind.FlowSequenceStart.type |
          _: TokenKind.Scalar | _: TokenKind.Alias | _: TokenKind.Anchor | _: TokenKind.Tag |
          _: TokenKind.MappingKey.type =>
        productions.prepend(ParseFlowSeqEntry)
      case _ =>
    }
    getNextEventImpl()
  }

  private def parseFlowPairKey(token: Token) =
    if (token.kind eq TokenKind.MappingKey) {
      in.popToken()
      productions
        .prepend(new ReturnEvent(t => Event(EventKind.MappingEnd, t.range)))
        .prepend(ParseFlowSeqPairValue)
        .prepend(ParseFlowNode)
      getNextEventImpl()
    } else throw ParseError.from(TokenKind.MappingKey, token)

  private def parseFlowPairValue(token: Token) =
    if (token.kind eq TokenKind.MappingValue) {
      in.popToken()
      productions.prepend(ParseFlowNode)
      getNextEventImpl()
    } else throw ParseError.from(TokenKind.MappingValue, token)

  private def parseFlowSeqComma(token: Token) = {
    if (token.kind eq TokenKind.Comma) {
      in.popToken()
      productions.prepend(ParseFlowSeqEntryOpt)
    }
    getNextEventImpl()
  }

  private def parseScalar(token: Token) =
    parseNodeAttributes(token) match {
      case (metadata, nextToken) =>
        nextToken.kind match {
          case TokenKind.Scalar(value, style, header) =>
            in.popToken()
            Event(new EventKind.Scalar(value, style, withHeader(metadata, header)), token.range)
          case TokenKind.Alias(alias) =>
            checkBareAlias(metadata, nextToken)
            in.popToken()
            Event(new EventKind.Alias(new Anchor(alias)), nextToken.range)
          case _: TokenKind.MappingValue.type if metadata ne NodeEventMetadata.empty =>
            // nothing but an anchor or a tag: `!!str : value`
            Event(new EventKind.Scalar("", ScalarStyle.Plain, metadata), nextToken.range)
          case _ =>
            throw ParseError.from(TokenKind.Scalar.toString, token)
        }
    }

  private def withHeader(metadata: NodeEventMetadata, header: Int): NodeEventMetadata =
    if (header == 0) metadata else metadata.withBlockHeader(header)

  private def parseFlowNode(token: Token) =
    parseNode(token, couldParseBlockCollection = false)

  private def parseNode(
      token: Token,
      couldParseBlockCollection: Boolean = true,
      indentlessSequence: Boolean = false
  ): Event = {
    val (metadata, nextToken) = parseNodeAttributes(token)
    nextToken.kind match {
      case a: TokenKind.Alias =>
        checkBareAlias(metadata, nextToken)
        in.popToken()
        Event(new EventKind.Alias(new Anchor(a.value)), nextToken.range)
      case _: TokenKind.MappingStart.type if couldParseBlockCollection =>
        in.popToken()
        productions.prepend(ParseMappingEnd).prepend(ParseMappingEntry)
        Event(new EventKind.MappingStart(metadata), nextToken.range)
      case _: TokenKind.SequenceStart.type if couldParseBlockCollection =>
        in.popToken()
        productions.prepend(ParseSequenceEnd).prepend(ParseSequenceEntry)
        Event(new EventKind.SequenceStart(metadata), nextToken.range)
      case _: TokenKind.SequenceValue.type if indentlessSequence =>
        productions.prepend(ParseMappingSequenceEnd).prepend(ParseSequenceEntry)
        Event(new EventKind.SequenceStart(metadata), nextToken.range)
      case _: TokenKind.FlowMappingStart.type =>
        in.popToken()
        productions.prepend(ParseFlowMappingEnd).prepend(ParseFlowMappingEntryOpt)
        Event(new EventKind.MappingStart(metadata, flow = true), nextToken.range)
      case _: TokenKind.FlowSequenceStart.type =>
        in.popToken()
        productions.prepend(ParseFlowSeqEnd).prepend(ParseFlowSeqEntryOpt)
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
  }

  // an alias stands for the anchored node: it cannot have properties of its own (YAML 1.2.2, 7.1)
  private def checkBareAlias(metadata: NodeEventMetadata, token: Token): Unit = {
    if (metadata.anchor.isDefined) throw ParseError.from("Alias cannot have an anchor", token)
    if (metadata.tag.isDefined) throw ParseError.from("Alias cannot have a tag", token)
  }

  // what a tag resolves to when it is a URI or a local tag
  private def toTag(value: String): Tag =
    if (Tag.coreSchemaValues.contains(value)) new CoreSchemaTag(value) else new CustomTag(value)

  @tailrec
  private def parseNodeAttributes(
      token: Token,
      metadata: NodeEventMetadata = NodeEventMetadata.empty
  ): (NodeEventMetadata, Token) = token.kind match {
    case a: TokenKind.Anchor =>
      if (metadata.anchor.isDefined) throw ParseError.from("A node cannot have two anchors", token)
      in.popToken()
      parseNodeAttributes(in.peekTokenUnsafe(), metadata.withAnchor(new Anchor(a.value)))
    case t: TokenKind.Tag =>
      if (metadata.tag.isDefined) throw ParseError.from("A node cannot have two tags", token)
      in.popToken()
      t.value match {
        case _: TagValue.NonSpecific.type =>
          // resolved by the composer; the events keep it, as test.event does
          parseNodeAttributes(in.peekTokenUnsafe(), metadata.withTag(ParserImpl.nonSpecificTag))
        case v: TagValue.Verbatim =>
          parseNodeAttributes(in.peekTokenUnsafe(), metadata.withTag(toTag(v.value)))
        case s: TagValue.Shorthand =>
          val handleKey = s.handle.value
          directives.get(handleKey) match {
            case Some(prefix) =>
              parseNodeAttributes(
                in.peekTokenUnsafe(),
                metadata.withTag(toTag(prefix.concat(s.rest)))
              )
            case _ =>
              throw ParseError.NoRegisteredTagDirective(handleKey, token)
          }
      }
    case _ => (metadata, token)
  }

  private def getNextEventImpl(): Event = {
    val token = in.peekTokenUnsafe()
    val p     = productions.removeHead()
    if (p eq ParseStreamStart) parseStreamStart(token)
    else if (p eq ParseStreamEnd) parseStreamEnd(token)
    else if (p eq ParseDocumentStart) parseDocumentStart(token)
    else if (p eq ParseDocumentEnd) parseDocumentEnd(token)
    else if (p eq ParseDocumentStartOpt) parseDocumentStartOpt(token)
    else if (p eq ParseNode) parseNode(token)
    else if (p eq ParseScalar) parseScalar(token)
    else if (p eq ParseMappingEnd) parseMappingEnd(token)
    else if (p eq ParseMappingEntry) parseMappingEntry(token)
    else if (p eq ParseMappingValue) parseMappingValue(token)
    else if (p eq ParseMappingEntryNode) parseMappingEntryNode(token)
    else if (p eq ParseMappingSequenceEnd) parseMappingSequenceEnd(token)
    else if (p eq ParseMappingEntryOpt) parseMappingEntryOpt(token)
    else if (p eq ParseSequenceEnd) parseSequenceEnd(token)
    else if (p eq ParseSequenceEntry) parseSequenceEntry(token)
    else if (p eq ParseSequenceEntryOpt) parseSequenceEntryOpt(token)
    else if (p eq ParseFlowNode) parseFlowNode(token)
    else if (p eq ParseFlowMappingEnd) parseFlowMappingEnd(token)
    else if (p eq ParseFlowMappingEntry) parseFlowMappingEntry(token)
    else if (p eq ParseFlowMappingEntryOpt) parseFlowMappingEntryOpt(token)
    else if (p eq ParseFlowMappingComma) parseFlowMappingComma(token)
    else if (p eq ParseFlowSeqEnd) parseFlowSeqEnd(token)
    else if (p eq ParseFlowSeqEntry) parseFlowSeqEntry(token)
    else if (p eq ParseFlowSeqEntryOpt) parseFlowSeqEntryOpt(token)
    else if (p eq ParseFlowSeqComma) parseFlowSeqComma(token)
    else if (p eq ParseFlowSeqPairKey) parseFlowPairKey(token)
    else if (p eq ParseFlowSeqPairValue) parseFlowPairValue(token)
    else p.asInstanceOf[ReturnEvent].produceEvent(token)
  }
}

object ParserImpl {
  private val nonSpecificTag: Tag = new CustomTag("!")

  def apply(in: Tokenizer): ParserImpl =
    new ParserImpl(in, ParseSettings.default.maxNestingDepth, false)
  def apply(in: Tokenizer, settings: ParseSettings): ParserImpl =
    new ParserImpl(in, settings.maxNestingDepth, settings.comments)
}
