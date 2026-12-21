package org.virtuslab.yaml.internal.load.reader

import scala.annotation.{switch, tailrec}
import org.virtuslab.yaml.ScannerError
import org.virtuslab.yaml.YamlError
import org.virtuslab.yaml.internal.load.TagHandle
import org.virtuslab.yaml.internal.load.TagPrefix
import org.virtuslab.yaml.internal.load.TagValue
import org.virtuslab.yaml.internal.load.reader.token.BlockChompingIndicator
import org.virtuslab.yaml.internal.load.reader.token.BlockChompingIndicator._
import org.virtuslab.yaml.internal.load.reader.token.ScalarStyle
import org.virtuslab.yaml.internal.load.reader.token.Token
import org.virtuslab.yaml.internal.load.reader.token.TokenKind
import org.virtuslab.yaml.internal.load.reader.token.TokenKind._
import org.virtuslab.yaml.internal.load.reader.Chars.EOF

import scala.collection.mutable

trait Tokenizer {
  def peekToken(): Either[YamlError, Token]

  /**
   * Peek a token or throw a ScannerError
   * @return a token
   */
  def peekTokenUnsafe(): Token
  def popToken(): Token
}

object Tokenizer {
  def make(str: String): Tokenizer = new StringTokenizer(str)
}

private final class StringTokenizer(str: String) extends Tokenizer {
  private val in  = new StringReader(str)
  private val ctx = new TokenizerContext(in)

  private var documentStartLine = -1

  override def peekToken(): Either[YamlError, Token] = {
    val tokens = ctx.tokens
    while (tokens.isEmpty) {
      try appendNextTokens(tokens)
      catch {
        case e: ScannerError => return new Left(e)
      }
    }
    new Right(tokens.apply(0))
  }

  override def peekTokenUnsafe(): Token = {
    val tokens = ctx.tokens
    while (tokens.isEmpty) appendNextTokens(tokens)
    tokens.apply(0)
  }

  override def popToken(): Token = ctx.tokens.removeHead()

  /**
  * Plain keys have to be resolved in the same line they were created, otherwise they are ordinary tokens.
  */
  private def shouldPopPlainKeys: Boolean = {
    val potentialKeys = ctx.potentialKeys
    ctx.isInBlockCollection && potentialKeys.nonEmpty &&
    potentialKeys.head.range.start.line != in.line
  }

  private def appendNextTokens(queue: mutable.ArrayDeque[Token]): Unit = {
    skipUntilNextToken()
    val closedBlockTokens = ctx.checkIndents(in.column)
    if (closedBlockTokens ne Nil) {
      ctx.popPotentialKeysTo(queue).appendAll(closedBlockTokens)
    } else if (shouldPopPlainKeys) ctx.popPotentialKeysTo(queue)
    (in.peek(): @switch) match {
      case '[' =>
        in.skipCharacter()
        ctx.enterFlowSequence
        ctx.isPlainKeyAllowed = true
        ctx.popPotentialKeysTo(queue).append(new Token(FlowSequenceStart, in.range))
      case ']' =>
        in.skipCharacter()
        ctx.leaveFlowSequence
        ctx.popPotentialKeysTo(queue).append(new Token(FlowSequenceEnd, in.range))
      case '{' =>
        in.skipCharacter()
        ctx.enterFlowMapping
        ctx.isPlainKeyAllowed = true
        ctx.popPotentialKeysTo(queue).append(new Token(FlowMappingStart, in.range))
      case '}' =>
        in.skipCharacter()
        ctx.leaveFlowMapping
        ctx.popPotentialKeysTo(queue).append(new Token(FlowMappingEnd, in.range))
      case '&' =>
        val anchorToken = parseAnchorToken(false)
        if (ctx.isPlainKeyAllowed) ctx.addPotentialKey(anchorToken)
        else queue.append(anchorToken)
      case '!' =>
        val range = in.range

        def parseVerbatimTag(): String = {
          val sb = new java.lang.StringBuilder
          sb.append('!')
          while ({
            val c = in.peek()
            c != '>' && Chars.isNsChar(c)
          }) sb.append(in.read())
          if (in.peek() != '>') {
            throw ScannerError.from(in.range, "Lacks '>' which closes verbatim tag attribute")
          }
          sb.append(in.read()).toString
        }

        def parseTagSuffix(): String = {
          val sb = new java.lang.StringBuilder
          while ({
            val c = in.peek()
            if (c == '[' || c == ']' || c == '{' || c == '}') {
              throw ScannerError.from(in.range, "Invalid character in tag")
            } else if (c == EOF) {
              throw ScannerError.from(in.range, "Input stream ended unexpectedly")
            }
            Chars.isNsChar(c)
          }) sb.append(in.read())
          try UrlDecoder.decode(sb.toString)
          catch {
            case _: IllegalArgumentException =>
              throw ScannerError.from(in.range, "Invalid percent-encoding in tag")
          }
        }

        def parseShorthandTag(second: Char): TagValue =
          second match {
            case '!' => // tag handle starts with '!!'
              in.skipCharacter()
              new TagValue.Shorthand(TagHandle.Secondary, parseTagSuffix())
            case _ => // tag handle starts with '!<char>' where char isn't space
              val sb = new java.lang.StringBuilder
              while ({
                val c = in.peek()
                if (c == '[' || c == ']' || c == '{' || c == '}') {
                  throw ScannerError.from(in.range, "Invalid character in tag")
                } else if (c == EOF) {
                  throw ScannerError.from(in.range, "Input stream ended unexpectedly")
                }
                Chars.isNsChar(c) && c != '!'
              }) sb.append(in.read())
              in.peek() match {
                case '!' =>
                  sb.insert(0, '!')    // prepend already skipped exclamation mark
                  sb.append(in.read()) // append ending exclamation mark
                  new TagValue.Shorthand(new TagHandle.Named(sb.toString), parseTagSuffix())
                case ' ' =>
                  new TagValue.Shorthand(TagHandle.Primary, sb.toString)
                case _ => throw ScannerError.from(in.range, "Invalid tag handle")
              }
          }

        in.skipCharacter() // skip first '!'
        val tag = new Tag(in.peek() match {
          case '<' =>
            new TagValue.Verbatim(parseVerbatimTag())
          case ' ' =>
            TagValue.NonSpecific
          case c =>
            if (c == EOF) {
              throw ScannerError.from(in.range, "Input stream ended unexpectedly")
            }
            parseShorthandTag(c.toChar)
        })
        val token = new Token(tag, range)
        if (ctx.isPlainKeyAllowed) ctx.addPotentialKey(token)
        else queue.append(token)
      case '%' =>
        val range = in.range
        in.skipCharacter() // skip %
        in.peek() match {
          case 'Y' if in.peekN(4) == "YAML" =>
            in.skipN(4)
            throw ScannerError.from(in.range, "YAML directives are not supported yet.")
          case 'T' if in.peekN(3) == "TAG" =>
            in.skipN(3)

            def parseTagHandle(): TagHandle =
              in.peek(1) match { // peeking next char!! current char is exclamation mark
                case ' ' =>
                  in.skipCharacter() // skip exclamation mark
                  TagHandle.Primary
                case '!' =>
                  in.skipN(2) // skip both exclamation marks
                  TagHandle.Secondary
                case _ =>
                  val sb = new java.lang.StringBuilder
                  sb.append(in.read())
                  while ({
                    val c = in.peek()
                    Chars.isNsChar(c) && c != '!'
                  }) sb.append(in.read())
                  sb.append(in.read())
                  new TagHandle.Named(sb.toString)
              }

            def parseTagPrefix(): TagPrefix = {
              skipSpaces()
              val c = in.peek()
              if (c == ',') {
                throw ScannerError.from(in.range, "Invalid tag prefix in TAG directive")
              }
              val sb = new java.lang.StringBuilder
              while (Chars.isNsChar(in.peek())) sb.append(in.read())
              val prefix = sb.toString
              if (c == '!') new TagPrefix.Local(prefix)
              else new TagPrefix.Global(prefix)
            }

            skipSpaces()
            if (in.peek() != '!') {
              throw ScannerError.from(in.range, "Tag handle in TAG directive should start with '!'")
            }
            queue.append(
              new Token(new TokenKind.TagDirective(parseTagHandle(), parseTagPrefix()), range)
            )
          case _ => throw ScannerError.from(in.range, "Unknown directive, expected YAML or TAG")
        }
      case '"' =>
        val sb = new java.lang.StringBuilder

        def hexValue(c: Int): Int =
          if (c >= '0' && c <= '9') c - 48
          else if (c >= 'a' && c <= 'f') c - 87
          else if (c >= 'A' && c <= 'F') c - 55
          else -1

        @tailrec
        def readScalar(): String = in.peek() match {
          case '"' =>
            in.skipCharacter()
            sb.toString
          case '\\' =>
            in.peek(1) match {
              case 'n' =>
                in.skipN(2)
                sb.append('\n')
                readScalar()
              case 'r' =>
                in.skipN(2)
                sb.append('\r')
                readScalar()
              case 't' =>
                in.skipN(2)
                sb.append('\t')
                readScalar()
              case 'b' =>
                in.skipN(2)
                sb.append('\b')
                readScalar()
              case 'f' =>
                in.skipN(2)
                sb.append('\f')
                readScalar()
              case '\n' | '\r' =>
                in.skipCharacter() // skip '\'
                in.skipCharacter() // skip the line break
                checkTabIndent(allowComment = false)
                var done = false
                while (!done) {
                  if (in.isWhite || in.isNewline) in.skipCharacter()
                  else done = true
                }
                checkNoDocumentMarkerInQuotedScalar()
                readScalar()
              case 'u' =>
                val h1 = hexValue(in.peek(2))
                val h2 = hexValue(in.peek(3))
                val h3 = hexValue(in.peek(4))
                val h4 = hexValue(in.peek(5))
                if ((h1 | h2 | h3 | h4) >= 0) {
                  in.skipN(6)
                  sb.append(((h1 << 12) | (h2 << 8) | (h3 << 4) | h4).toChar)
                } else {
                  in.skipN(2)
                  sb.append('u')
                }
                readScalar()
              case EOF =>
                throw ScannerError.from(in.range, "Unterminated double quoted scalar")
              case c =>
                in.skipN(2)
                sb.append(c.toChar)
                readScalar()
            }
          case EOF =>
            throw ScannerError.from(in.range, "Unterminated double quoted scalar")
          case c =>
            if (in.isNewline) {
              in.skipCharacter()
              checkTabIndent(allowComment = false)
              var emptyLines = 0
              var continue   = true
              while (continue) {
                if (in.isWhite) in.skipCharacter()
                else if (in.isNewline) {
                  emptyLines += 1
                  in.skipCharacter()
                  checkTabIndent(allowComment = false)
                } else continue = false
              }
              checkNoDocumentMarkerInQuotedScalar()
              if (emptyLines == 0) sb.append(' ')
              else {
                var i = 0
                while (i < emptyLines) {
                  sb.append('\n')
                  i += 1
                }
              }
            } else {
              in.skipCharacter()
              sb.append(c.toChar)
            }
            readScalar()
        }

        val isPlainKeyAllowed = ctx.isPlainKeyAllowed
        val range             = in.range
        in.skipCharacter() // skip opening double quote
        val scalarToken =
          new Token(Scalar(readScalar(), ScalarStyle.DoubleQuoted), range.withEndPos(in.pos))
        if (isPlainKeyAllowed) ctx.addPotentialKey(scalarToken)
        else queue.append(scalarToken)
      case '\'' =>
        val sb = new java.lang.StringBuilder

        @tailrec
        def readScalar(): String = (in.peek(): @switch) match {
          case '\'' =>
            if (in.peek(1) == '\'') {
              in.skipN(2)
              sb.append('\'')
              readScalar()
            } else {
              in.skipCharacter()
              sb.toString
            }
          case EOF =>
            throw ScannerError.from(in.range, "Unterminated single quoted scalar")
          case c =>
            if (in.isNewline) {
              in.skipCharacter()
              checkTabIndent(allowComment = false)
              var emptyLines = 0
              var continue   = true
              while (continue) {
                if (in.isWhite) in.skipCharacter()
                else if (in.isNewline) {
                  emptyLines += 1
                  in.skipCharacter()
                  checkTabIndent(allowComment = false)
                } else continue = false
              }
              checkNoDocumentMarkerInQuotedScalar()
              if (emptyLines == 0) sb.append(' ')
              else {
                var i = 0
                while (i < emptyLines) {
                  sb.append('\n')
                  i += 1
                }
              }
            } else {
              in.skipCharacter()
              sb.append(c.toChar)
            }
            readScalar()
        }

        val isPlainKeyAllowed = ctx.isPlainKeyAllowed
        val range             = in.range
        in.skipCharacter() // skip single quote
        val scalarToken =
          new Token(Scalar(readScalar(), ScalarStyle.SingleQuoted), range.withEndPos(in.pos))
        if (isPlainKeyAllowed) ctx.addPotentialKey(scalarToken)
        else queue.append(scalarToken)
      case '>' =>
        val sb    = new java.lang.StringBuilder
        val range = in.range
        in.skipCharacter() // skip >
        var indentation       = parseIndentationIndicator()
        val chompingIndicator = parseChompingIndicator()
        if (indentation eq None) indentation = parseIndentationIndicator()
        parseBlockHeader()
        if (indentation eq None) {
          checkBlockScalarLeadingTab()
          skipUntilNextToken()
        }
        val foldedIndent = indentation match {
          case Some(fi) => blockScalarIndent(fi)
          case _        => in.column
        }
        skipUntilNextIndent(foldedIndent)

        @tailrec
        def readFolded(
            prevCharWasNewline: Boolean = false,
            thisLineIsIndented: Boolean = false
        ): String = {
          in.peek() match {
            case _ if in.isNewline =>
              ctx.isPlainKeyAllowed = true
              if (in.isNextNewline) {
                while (in.isNextNewline) {
                  in.skipCharacter()
                  sb.append('\n')
                }
                if (in.peek() != EOF) {
                  in.skipCharacter()
                  skipUntilNextIndent(foldedIndent)
                }
                if (in.column != foldedIndent || in.peek() == EOF || isDocumentMarker) {
                  if (chompingIndicator eq BlockChompingIndicator.Keep) sb.append('\n')
                  sb.toString
                } else readFolded(prevCharWasNewline = true)
              } else {
                in.skipCharacter() // skip newline
                skipUntilNextIndent(foldedIndent)
                if (in.column != foldedIndent || in.peek() == EOF || isDocumentMarker) {
                  chompingIndicator match {
                    case _: Keep.type => // if keep, strip all trailing newlines and spaces but count them and append counted amount of newlines
                      var count = 1
                      while ({
                        val lastChar = sb.charAt(sb.length - 1)
                        lastChar == '\n' || lastChar == ' '
                      }) {
                        sb.deleteCharAt(sb.length - 1)
                        count += 1
                      }
                      while (count > 0) {
                        sb.append('\n')
                        count -= 1
                      }
                    case _: Strip.type => // if strip, strip all trailing newlines and spaces
                      while ({
                        val lastChar = sb.charAt(sb.length - 1)
                        lastChar == '\n' || lastChar == ' '
                      }) sb.deleteCharAt(sb.length - 1)
                    case _ => // if clip, strip all trailing newlines and spaces and append a single newline
                      while ({
                        val lastChar = sb.charAt(sb.length - 1)
                        lastChar == '\n' || lastChar == ' '
                      }) sb.deleteCharAt(sb.length - 1)
                      sb.append('\n')
                  }
                  sb.toString // final result
                } else {
                  sb.append({
                    if (prevCharWasNewline || thisLineIsIndented) '\n'
                    else ' '
                  })
                  readFolded(prevCharWasNewline = true)
                }
              }
            case ' ' if in.column == foldedIndent => // beginning of a line that is indented
              if (prevCharWasNewline) { // we are at the beginning of a line that is indented
                sb.setCharAt(sb.length() - 1, '\n') // replace last space with a newline
              }
              sb.append(in.read())
              readFolded(thisLineIsIndented = true)
            case EOF => sb.toString
            case _ =>
              sb.append(in.read())
              readFolded(thisLineIsIndented = thisLineIsIndented)
          }
        }

        val chompedScalar =
          if (isDocumentMarker) ""
          else chompingIndicator.removeBlankLinesAtEnd(readFolded())
        queue.append(new Token(Scalar(chompedScalar, ScalarStyle.Folded), range))
      case '|' =>
        val sb    = new java.lang.StringBuilder
        val range = in.range
        in.skipCharacter() // skip |
        var indentation       = parseIndentationIndicator()
        val chompingIndicator = parseChompingIndicator()
        if (indentation eq None) indentation = parseIndentationIndicator()
        parseBlockHeader()
        if (indentation eq None) {
          checkBlockScalarLeadingTab()
          in.skipWhitespaces()
        }
        val foldedIndent = indentation match {
          case Some(fi) => blockScalarIndent(fi)
          case _        => in.column
        }
        skipUntilNextIndent(foldedIndent)

        @tailrec
        def readLiteral(): String =
          if (in.peek() == EOF) sb.toString
          else if (in.isNewline) {
            sb.append(in.read())
            ctx.isPlainKeyAllowed = true
            skipUntilNextIndent(foldedIndent)
            if (!(in.isWhite || in.isNewline) && in.column != foldedIndent || isDocumentMarker)
              sb.toString
            else readLiteral()
          } else {
            sb.append(in.read())
            readLiteral()
          }

        val chompedScalar =
          if (isDocumentMarker) ""
          else chompingIndicator.removeBlankLinesAtEnd(readLiteral())
        queue.append(new Token(Scalar(chompedScalar, ScalarStyle.Literal), range))
      case '*' =>
        val aliasToken = parseAnchorToken(true)
        if (ctx.isPlainKeyAllowed) ctx.addPotentialKey(aliasToken)
        else queue.append(aliasToken)
      case ',' =>
        in.skipCharacter()
        ctx.isPlainKeyAllowed = true
        ctx.popPotentialKeysTo(queue).append(new Token(Comma, in.range))
      case EOF =>
        ctx
          .popPotentialKeysTo(queue)
          .appendAll(ctx.checkIndents(-1))
          .append(new Token(StreamEnd, in.range))
      case c =>
        if (
          c == ':' && (in.isNextBlankOrEnd || (ctx.isInFlowCollection && ctx.isPlainKeyAllowed))
        ) {
          in.skipCharacter() // skip
          val mappingValueToken = new Token(MappingValue, in.range)
          if (ctx.isInBlockCollection) {
            val potentialKeys = ctx.potentialKeys
            if (potentialKeys.isEmpty) {
              throw ScannerError.from("Not found expected key for value", mappingValueToken)
            }
            val firstSimpleKey = potentialKeys.head
            val start          = firstSimpleKey.start
            if (ctx.indent < start.column) {
              if (start.line == documentStartLine) {
                throw ScannerError.from(
                  "Block mapping is not allowed on the document start line",
                  mappingValueToken
                )
              }
              ctx.addIndent(start.column)
              queue.append(new Token(MappingStart, firstSimpleKey.range))
            }
            firstSimpleKey.end match {
              case Some(end) if end.line > start.line =>
                throw ScannerError.from("Mapping value is not allowed", mappingValueToken)
              case _ =>
            }
          }
          ctx.isPlainKeyAllowed = false
          ctx
            .popPotentialKeysTo(queue.append(new Token(MappingKey, in.range)))
            .append(mappingValueToken)
        } else if (c == '-' && in.column == 0 && isDocumentStart) {
          documentStartLine = in.line
          in.skipN(if (in.peek(3) == EOF) 3 else 4)
          queue.appendAll(ctx.parseDocumentStart(in.column))
        } else if (c == '-' && in.isNextBlankOrEnd) {
          // when last indent is lesser than current one, it means that this is start of the sequence
          if (ctx.isInBlockCollection && ctx.indent < in.column) {
            ctx.addIndent(in.column)
            queue.append(new Token(SequenceStart, in.range))
          }
          if (ctx.isInBlockCollection && !ctx.isPlainKeyAllowed) {
            throw ScannerError.from(in.range, "cannot start sequence")
          }
          in.skipCharacter() // skip '-'
          checkNoTabBeforeNestedSequence()
          ctx.popPotentialKeysTo(queue).append(new Token(SequenceValue, in.range))
        } else if (c == '.' && in.column == 0 && isDocumentEnd) {
          in.skipN(3)
          var next = in.peek()
          while (next == ' ' || next == '\t') {
            in.skipCharacter()
            next = in.peek()
          }
          if (next != '#' && next != EOF && !in.isNewline) {
            throw ScannerError.from(in.range, "Content is not allowed after document end marker")
          }
          queue.appendAll(ctx.parseDocumentEnd())
        } else {
          val isInFlowCollection = ctx.isInFlowCollection

          // Skips characters of a plain scalar till the end of the current line or the scalar
          @tailrec
          def skipLine(): Unit = {
            val c = in.peek()
            if (
              !(c == EOF ||
                c == ':' && (in.isNextBlankOrEnd || in.peek(1) == ',' && isInFlowCollection) ||
                Chars.isWhite(c) && in.peek(1) == '#' ||
                c == '.' && in.column == 0 && isDocumentEnd ||
                c == '-' && in.column == 0 && isDocumentStart ||
                !ctx.isAllowedSpecialCharacter(c) ||
                Chars.isBreak(c))
            ) {
              in.skipCharacter()
              // fast path: skip characters that cannot end the scalar or the line
              val from  = in.offset
              val limit = str.length
              var i     = from
              while (
                i < limit && {
                  val ch = str.charAt(i)
                  if (ch == ' ' || ch == '\t') i + 1 == limit || str.charAt(i + 1) != '#'
                  else
                    (ch > ' ' && (ch < '\u007f' || ch > '\u009f' && ch < '\ufffe')) && ch != ':' &&
                    !(isInFlowCollection && (ch == ',' || ch == ']' || ch == '}'))
                }
              ) i += 1
              in.skipInLine(i - from)
              skipLine()
            }
          }

          @tailrec
          def readLines(sb: java.lang.StringBuilder): String = {
            ctx.isPlainKeyAllowed = true
            if (in.isNextNewline) {
              while (in.isNextNewline) {
                in.skipCharacter()
                sb.append('\n')
              }
            } else sb.append(' ')
            skipUntilNextToken()
            if (in.column > ctx.indent) {
              val from = in.offset
              skipLine()
              sb.append(str, from, in.offset)
              if (in.isNewline) readLines(sb)
              else sb.toString
            } else sb.toString
          }

          def readScalar(): String = {
            val from = in.offset
            skipLine()
            if (in.isNewline) readLines(new java.lang.StringBuilder().append(str, from, in.offset))
            else str.substring(from, in.offset)
          }

          val isPlainKeyAllowed = ctx.isPlainKeyAllowed
          val range             = in.range
          val scalarToken =
            new Token(Scalar(readScalar().trim, ScalarStyle.Plain), range.withEndPos(in.pos))
          if (isPlainKeyAllowed) ctx.addPotentialKey(scalarToken)
          else queue.append(scalarToken)
        }
    }
  }

  private def isDocumentStart = {
    val c1 = in.peek(1)
    val c2 = in.peek(2)
    val c3 = in.peek(3)
    c1 == '-' && c2 == '-' && Chars.isBlankOrEnd(c3)
  }

  private def isDocumentEnd = {
    val c1 = in.peek(1)
    val c2 = in.peek(2)
    val c3 = in.peek(3)
    c1 == '.' && c2 == '.' && Chars.isBlankOrEnd(c3)
  }

  /**
   * Document markers are recognized only at the start of a line - https://yaml.org/spec/1.2.2/#912-document-markers
   */
  private def isDocumentMarker: Boolean = in.column == 0 && {
    val c = in.peek()
    c == '-' && isDocumentStart || c == '.' && isDocumentEnd
  }

  private def checkNoDocumentMarkerInQuotedScalar(): Unit =
    if (isDocumentMarker) {
      throw ScannerError.from(in.range, "Document marker is not allowed inside a quoted scalar")
    }

  private def parseAnchorToken(isAlias: Boolean): Token = {
    val sb = new java.lang.StringBuilder

    @tailrec
    def readAnchorName(): String = {
      val c = in.peek()
      if (c == EOF) sb.toString
      else if (Chars.isNsAnchorChar(c)) {
        sb.append(in.read())
        readAnchorName()
      } else sb.toString
    }

    val range = in.range
    in.skipCharacter()
    val name = readAnchorName()
    new Token(
      {
        if (isAlias) new Alias(name)
        else new Anchor(name)
      },
      range
    )
  }

  /**
   * This header is followed by a non-content line break with an optional comment.
   */
  private def parseBlockHeader(): Unit = {
    var c         = 0
    var separated = false
    while ({
      c = in.peek()
      Chars.isWhite(c)
    }) {
      separated = true
      in.skipCharacter()
    }
    if (c == '#') {
      if (!separated) {
        throw ScannerError.from(
          in.range,
          "A comment must be separated from the block scalar header"
        )
      }
      skipComment()
    } else if (c != EOF && !in.isNewline) {
      throw ScannerError.from(in.range, "Unexpected character after the block scalar header")
    }
    if (in.isNewline) in.skipCharacter()
  }

  /**
   * final break interpretation - https://yaml.org/spec/1.2/#b-chomped-last(t)
   */
  private def parseChompingIndicator(): BlockChompingIndicator =
    in.peek() match {
      case '-' =>
        in.skipCharacter()
        BlockChompingIndicator.Strip
      case '+' =>
        in.skipCharacter()
        BlockChompingIndicator.Keep
      case _ => BlockChompingIndicator.Clip
    }

  /**
   * The indentation indicator is relative to the indentation of the parent node,
   * which is 0 for a block scalar at the top level of a document.
   */
  private def blockScalarIndent(indentationIndicator: Int): Int =
    Math.max(ctx.indent, 0) + indentationIndicator

  private def parseIndentationIndicator(): Option[Int] = {
    val c = in.peek()
    if (c >= '1' && c <= '9') {
      in.skipCharacter()
      new Some(c - '0')
    } else None
  }

  def skipUntilNextToken(): Unit = {
    if (in.column == 0) checkTabIndent(allowComment = true)
    var c = 0
    while ({
      c = in.peek()
      if (c == '#') {
        checkCommentSeparated()
        skipComment()
        c = in.peek()
      }
      Chars.isWhite(c) || Chars.isBreak(c)
    }) {
      val isBreak = Chars.isBreak(c)
      if (isBreak) ctx.isPlainKeyAllowed = true
      in.skipCharacter()
      if (isBreak) checkTabIndent(allowComment = true)
    }
  }

  /**
   * A nested block sequence on the same line as its parent entry is indented with spaces: `-\t-`
   * is an error.
   */
  private def checkNoTabBeforeNestedSequence(): Unit = {
    var k      = 0
    var sawTab = false
    while (Chars.isWhite(in.peek(k))) {
      if (in.peek(k) == '\t') sawTab = true
      k += 1
    }
    if (sawTab && in.peek(k) == '-' && Chars.isBlankOrEnd(in.peek(k + 1))) {
      throw ScannerError.from(in.range, "Tabs are not allowed as indentation of a nested sequence")
    }
  }

  /**
   * Leading lines of a block scalar without an indentation indicator. A tab in the indentation
   * of a line that holds more than whitespace cannot be content of the scalar, and leading empty
   * lines may not be indented more than the first line with content.
   */
  private def checkBlockScalarLeadingTab(): Unit = {
    var k        = 0
    var maxBlank = 0
    var done     = false
    while (!done) {
      var spaces = 0
      while (in.peek(k + spaces) == ' ') spaces += 1
      val c = in.peek(k + spaces)
      if (c == '\t' && spaces <= ctx.indent) {
        throw ScannerError.from(in.range, "Tabs are not allowed as indentation of a block scalar")
      }
      var j = k + spaces
      while (Chars.isWhite(in.peek(j))) j += 1
      val brk = in.breakLength(j)
      if (brk > 0) {
        maxBlank = Math.max(maxBlank, spaces)
        k = j + brk
      } else {
        if (in.peek(j) != EOF && spaces > ctx.indent && spaces < maxBlank) {
          throw ScannerError.from(
            in.range,
            "Leading empty lines of a block scalar are indented more than its first line"
          )
        }
        done = true
      }
    }
  }

  /** A comment must start the line or follow s-white. */
  private def checkCommentSeparated(): Unit = {
    val before = in.peek(-1)
    if (before != EOF && !Chars.isWhite(before) && !Chars.isBreak(before)) {
      throw ScannerError.from(
        in.range,
        "A comment must be separated from other tokens by whitespace"
      )
    }
  }

  /**
   * The cursor is at the start of a line. Indentation is made of spaces only: a tab in it is an
   * error when content follows and the spaces before it do not already reach past the enclosing
   * block indentation. Blank lines (and, when allowed, comment lines) may hold tabs.
   */
  private def checkTabIndent(allowComment: Boolean): Unit = {
    var spaces = 0
    while (in.peek(spaces) == ' ') spaces += 1
    if (in.peek(spaces) == '\t' && spaces <= ctx.indent) {
      var k = spaces
      while (Chars.isWhite(in.peek(k))) k += 1
      val c = in.peek(k)
      if (!(c == EOF || Chars.isBreak(c) || allowComment && c == '#')) {
        throw ScannerError.from(in.range, "Tabs are not allowed as indentation")
      }
    }
  }

  def skipSpaces(): Unit =
    while (in.peek() == ' ') in.skipCharacter()

  def skipUntilNextIndent(indentBlock: Int): Unit =
    while (in.peek() == ' ' && in.column < indentBlock) in.skipCharacter()

  def skipUntilNextChar() = in.skipWhitespaces()

  private def skipComment(): Unit =
    while (in.peek() != EOF && !in.isNewline) in.skipCharacter()
}
