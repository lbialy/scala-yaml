package org.virtuslab.yaml.internal.load.reader

import scala.annotation.{switch, tailrec}
import org.virtuslab.yaml.Range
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
    while (ctx.needMoreTokens()) {
      try appendNextTokens(tokens)
      catch {
        case e: ScannerError => return new Left(e)
      }
    }
    new Right(tokens.apply(0))
  }

  override def peekTokenUnsafe(): Token = {
    val tokens = ctx.tokens
    while (ctx.needMoreTokens()) appendNextTokens(tokens)
    tokens.apply(0)
  }

  override def popToken(): Token = {
    ctx.tokensParsed += 1
    ctx.tokens.removeHead()
  }

  /**
   * Appends a token that may start an implicit key (scalar, anchor, tag, alias): when a simple
   * key is allowed here the token becomes the candidate, and no other token can until a `:` or a
   * new line. `start` is where the token began.
   */
  private def appendKeyToken(queue: mutable.ArrayDeque[Token], token: Token, start: Range): Unit = {
    if (ctx.allowSimpleKey) ctx.saveSimpleKey(start)
    ctx.allowSimpleKey = false
    queue.append(token)
  }

  private def appendNextTokens(queue: mutable.ArrayDeque[Token]): Unit = {
    skipUntilNextToken()
    ctx.dropStaleSimpleKeys()
    val closedBlockTokens = ctx.checkIndents(in.column)
    if (closedBlockTokens ne Nil) queue.appendAll(closedBlockTokens)
    (in.peek(): @switch) match {
      case '[' =>
        in.skipCharacter()
        ctx.enterFlowSequence
        ctx.allowKeys()
        queue.append(new Token(FlowSequenceStart, in.range))
      case ']' =>
        in.skipCharacter()
        ctx.removeSimpleKey()
        ctx.leaveFlowSequence
        ctx.allowSimpleKey = false
        queue.append(new Token(FlowSequenceEnd, in.range))
      case '{' =>
        in.skipCharacter()
        ctx.enterFlowMapping
        ctx.allowKeys()
        queue.append(new Token(FlowMappingStart, in.range))
      case '}' =>
        in.skipCharacter()
        ctx.removeSimpleKey()
        ctx.leaveFlowMapping
        ctx.allowSimpleKey = false
        queue.append(new Token(FlowMappingEnd, in.range))
      case '&' =>
        val anchorToken = parseAnchorToken(false)
        appendKeyToken(queue, anchorToken, anchorToken.range)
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
        appendKeyToken(queue, new Token(tag, range), range)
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
        // an escape sequence produces content: whitespace it yields is never folded away
        var trimFloor = 0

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
                trimFloor = sb.length
                readScalar()
              case 'r' =>
                in.skipN(2)
                sb.append('\r')
                trimFloor = sb.length
                readScalar()
              case 't' =>
                in.skipN(2)
                sb.append('\t')
                trimFloor = sb.length
                readScalar()
              case 'b' =>
                in.skipN(2)
                sb.append('\b')
                trimFloor = sb.length
                readScalar()
              case 'f' =>
                in.skipN(2)
                sb.append('\f')
                trimFloor = sb.length
                readScalar()
              case '\n' | '\r' =>
                in.skipCharacter() // skip '\'
                foldFlowBreak(sb, trimFloor, escaped = true)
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
                trimFloor = sb.length
                readScalar()
              case EOF =>
                throw ScannerError.from(in.range, "Unterminated double quoted scalar")
              case c =>
                in.skipN(2)
                sb.append(c.toChar)
                trimFloor = sb.length
                readScalar()
            }
          case EOF =>
            throw ScannerError.from(in.range, "Unterminated double quoted scalar")
          case c =>
            if (in.isNewline) {
              foldFlowBreak(sb, trimFloor, escaped = false)
              checkNoDocumentMarkerInQuotedScalar()
            } else {
              in.skipCharacter()
              sb.append(c.toChar)
            }
            readScalar()
        }

        val range = in.range
        in.skipCharacter() // skip opening double quote
        val scalarToken =
          new Token(Scalar(readScalar(), ScalarStyle.DoubleQuoted), range.withEndPos(in.pos))
        appendKeyToken(queue, scalarToken, range)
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
              foldFlowBreak(sb, 0, escaped = false)
              checkNoDocumentMarkerInQuotedScalar()
            } else {
              in.skipCharacter()
              sb.append(c.toChar)
            }
            readScalar()
        }

        val range = in.range
        in.skipCharacter() // skip single quote
        val scalarToken =
          new Token(Scalar(readScalar(), ScalarStyle.SingleQuoted), range.withEndPos(in.pos))
        appendKeyToken(queue, scalarToken, range)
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
        ctx.allowKeys() // the scalar consumed its last line break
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
        ctx.allowKeys() // the scalar consumed its last line break
        queue.append(new Token(Scalar(chompedScalar, ScalarStyle.Literal), range))
      case '*' =>
        val aliasToken = parseAnchorToken(true)
        appendKeyToken(queue, aliasToken, aliasToken.range)
      case ',' =>
        in.skipCharacter()
        ctx.removeSimpleKey()
        ctx.allowKeys()
        queue.append(new Token(Comma, in.range))
      case EOF =>
        ctx.clearSimpleKeys()
        ctx.allowSimpleKey = false
        queue
          .appendAll(ctx.checkIndents(-1))
          .append(new Token(StreamEnd, in.range))
      case c =>
        if (c == ':' && (in.isNextBlankOrEnd || (ctx.isInFlowCollection && !ctx.afterColon))) {
          in.skipCharacter() // skip
          val mappingValueToken = new Token(MappingValue, in.range)
          if (ctx.hasSimpleKey) {
            val keyStart = ctx.simpleKeyStart
            val start    = keyStart.start
            val index    = ctx.simpleKeyIndex
            ctx.takeSimpleKey()
            queue.insert(index, new Token(MappingKey, in.range))
            if (ctx.isInBlockCollection && ctx.indent < start.column) {
              if (start.line == documentStartLine) {
                throw ScannerError.from(
                  "Block mapping is not allowed on the document start line",
                  mappingValueToken
                )
              }
              ctx.addIndent(start.column)
              queue.insert(index, new Token(MappingStart, keyStart))
            }
          } else if (ctx.isInBlockCollection) {
            // an empty key is not supported yet (group D)
            throw ScannerError.from("Not found expected key for value", mappingValueToken)
          } else queue.append(new Token(MappingKey, in.range))
          ctx.allowSimpleKey = false
          ctx.afterColon = true
          queue.append(mappingValueToken)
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
          if (ctx.isInBlockCollection && !ctx.allowSimpleKey) {
            throw ScannerError.from(in.range, "cannot start sequence")
          }
          in.skipCharacter() // skip '-'
          checkNoTabBeforeNestedSequence()
          ctx.allowKeys() // `- a: b` starts a mapping on the same line
          queue.append(new Token(SequenceValue, in.range))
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
            foldFlowBreak(sb, 0, escaped = false, commentEnds = true)
            // a comment, a document marker or less indentation ends the scalar
            if (in.column > ctx.indent && !in.isEnd && in.peek() != '#') {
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

          val range     = in.range
          val startLine = in.line
          val scalarToken =
            new Token(Scalar(readScalar().trim, ScalarStyle.Plain), range.withEndPos(in.pos))
          appendKeyToken(queue, scalarToken, range)
          // a scalar that ended on a later line has consumed the line break
          if (in.line != startLine) ctx.allowKeys()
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
      if (c == '\t') checkTabIndent(allowComment = true)
      else if (Chars.isBreak(c)) ctx.allowKeys()
      in.skipCharacter()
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
    val before = in.peekBack(1)
    if (before != EOF && !Chars.isWhite(before) && !Chars.isBreak(before)) {
      throw ScannerError.from(
        in.range,
        "A comment must be separated from other tokens by whitespace"
      )
    }
  }

  /**
   * The cursor is on a tab. Indentation is made of spaces only: when the tab is in the
   * indentation of its line, content follows it, and the spaces before it do not already reach
   * past the enclosing block indentation, that is an error. Blank lines (and, when allowed,
   * comment lines) may hold tabs.
   */
  private def checkTabIndent(allowComment: Boolean): Unit = {
    val spaces = in.column
    if (spaces <= ctx.indent) {
      var i = 1
      while (i <= spaces && in.peekBack(i) == ' ') i += 1
      if (i > spaces) {
        var k = 0
        while (Chars.isWhite(in.peek(k))) k += 1
        val c = in.peek(k)
        if (!(c == EOF || Chars.isBreak(c) || allowComment && c == '#')) {
          throw ScannerError.from(in.range, "Tabs are not allowed as indentation")
        }
      }
    }
  }

  def skipSpaces(): Unit =
    while (in.peek() == ' ') in.skipCharacter()

  def skipUntilNextIndent(indentBlock: Int): Unit =
    while (in.peek() == ' ' && in.column < indentBlock) in.skipCharacter()

  /**
   * Flow line folding (YAML 1.2.2, 6.5), shared by plain, single-quoted and double-quoted
   * scalars (`commentEnds`: a `#` line ends the scalar instead of being content). The cursor is on a
   * line break inside the scalar. The white space that ended the
   * line is dropped from `sb` (but not below `trimFloor`: what an escape produced stays), the break
   * and the empty lines after it are consumed together with the indentation of the first
   * non-empty line, and the result is one space (no empty line) or one `\n` per empty line. An
   * escaped break (`\` before it) is not content: it yields no space, and the white space before
   * it is kept.
   */
  private def foldFlowBreak(
      sb: java.lang.StringBuilder,
      trimFloor: Int,
      escaped: Boolean,
      commentEnds: Boolean = false
  ): Unit = {
    if (!escaped) {
      var end = sb.length
      while (end > trimFloor && Chars.isWhite(sb.charAt(end - 1))) end -= 1
      sb.setLength(end)
    }
    in.skipCharacter() // the line break
    var emptyLines = 0
    var continue   = true
    while (continue) {
      if (in.peek() == '\t') checkTabIndent(allowComment = commentEnds)
      if (in.isWhite) in.skipCharacter()
      else if (in.isNewline) {
        emptyLines += 1
        in.skipCharacter()
      } else continue = false
    }
    if (emptyLines == 0) {
      if (!escaped) sb.append(' ')
    } else {
      var i = 0
      while (i < emptyLines) {
        sb.append('\n')
        i += 1
      }
    }
  }

  private def skipComment(): Unit =
    while (in.peek() != EOF && !in.isNewline) in.skipCharacter()
}
