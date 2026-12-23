package org.virtuslab.yaml.internal.load.reader

import scala.annotation.switch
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

trait Tokenizer {
  def peekToken(): Either[YamlError, Token]

  /**
   * Peek a token or throw a ScannerError
   * @return a token
   */
  def peekTokenUnsafe(): Token
  def popToken(): Token

  /*
   * The three methods below let the parser read a token without the Token object. The defaults go
   * through `peekTokenUnsafe` and `popToken`, so other implementations of this trait keep compiling;
   * StringTokenizer overrides all three.
   */

  /** The kind of the next token; throws a ScannerError. */
  private[yaml] def peekKind(): TokenKind = peekTokenUnsafe().kind

  /** The range of the next token, which `peekKind` must have returned. */
  private[yaml] def headRange: Range = peekTokenUnsafe().range

  /** Takes the next token, which `peekKind` must have returned. */
  private[yaml] def skipToken(): Unit = { popToken(); () }

  /**
   * The comments and blank lines the scanner has passed that are located before `offset`, in
   * source order, removed from the queue. Always empty unless the tokenizer keeps comments.
   */
  def takeCommentsBefore(offset: Int): List[CommentRecord] = Nil
}

object Tokenizer {
  def make(str: String): Tokenizer = new StringTokenizer(str, false)

  /** With `comments`, the tokenizer records the comments and blank lines it skips. */
  def make(str: String, comments: Boolean): Tokenizer = new StringTokenizer(str, comments)
}

private final class StringTokenizer(str: String, comments: Boolean) extends Tokenizer {
  private val in  = new StringReader(str)
  private val ctx = new TokenizerContext(in)

  // the comments and blank lines skipped so far (comments on only), in source order
  private val recorded = new java.util.ArrayDeque[CommentRecord]

  override def takeCommentsBefore(offset: Int): List[CommentRecord] = {
    var out: List[CommentRecord] = Nil
    while (!recorded.isEmpty && recorded.peekFirst().offset < offset) out ::= recorded.pollFirst()
    out.reverse
  }

  // nothing but white space between the start of the line and the cursor
  private def onlyWhiteBefore(): Boolean = {
    var n = 1
    var c = in.peekBack(n)
    while (c != EOF && !Chars.isBreak(c)) {
      if (!Chars.isWhite(c)) return false
      n += 1
      c = in.peekBack(n)
    }
    true
  }

  // the cursor is on a `#`
  private def recordComment(): Unit = {
    val sb = new java.lang.StringBuilder
    var k  = 1
    var c  = in.peek(k)
    while (c != EOF && !Chars.isBreak(c)) {
      sb.append(c.toChar)
      k += 1
      c = in.peek(k)
    }
    recorded.addLast(
      new CommentRecord(
        in.offset,
        in.line,
        in.column,
        false,
        in.line == lastNodeEndLine && !onlyWhiteBefore(),
        sb.toString
      )
    )
  }

  // The blank lines among the characters from `from` (a line break, the end of the line of a
  // plain scalar that has just ended) up to the cursor, which the scalar scanner has passed over.
  private def recordConsumedBlankLines(from: Int, firstLine: Int): Unit = {
    val to        = in.offset
    var i         = from
    var line      = firstLine
    var onlyWhite = false // the first line is the scalar's own
    while (i < to) {
      val ch = str.charAt(i)
      if (ch == '\n' || ch == '\r') {
        if (ch == '\r' && i + 1 < to && str.charAt(i + 1) == '\n') i += 1
        if (onlyWhite) recorded.addLast(new CommentRecord(i, line, 0, true, false, ""))
        line += 1
        onlyWhite = true
      } else if (ch != ' ' && ch != '\t') onlyWhite = false
      i += 1
    }
  }

  // the cursor is on a line break: record it when its line holds nothing
  private def recordBlankLine(): Unit =
    if (onlyWhiteBefore()) {
      recorded.addLast(new CommentRecord(in.offset, in.line, 0, true, false, ""))
    }

  private var documentStartLine = -1

  // the head of the queue once it may be handed out, until it is popped: the parser looks at a
  // token several times
  private var ready: TokenKind = null

  override def peekToken(): Either[YamlError, Token] =
    try new Right(peekTokenUnsafe())
    catch {
      case e: ScannerError => new Left(e)
    }

  override def peekTokenUnsafe(): Token = {
    val kind = peekKind()
    new Token(kind, headRange)
  }

  private[yaml] override def peekKind(): TokenKind = {
    if (ready eq null) {
      val tokens = ctx.tokens
      while (ctx.needMoreTokens()) appendNextTokens()
      ready = tokens.head
    }
    ready
  }

  private[yaml] override def headRange: Range = ctx.tokens.headRange

  override def popToken(): Token = {
    val token = peekTokenUnsafe()
    skipToken()
    token
  }

  private[yaml] override def skipToken(): Unit = {
    ready = null
    ctx.tokensParsed += 1
    ctx.tokens.removeHead()
  }

  /**
   * Appends a token that may start an implicit key (scalar, anchor, tag, alias): when a simple
   * key is allowed here the token becomes the candidate, and no other token can until a `:` or a
   * new line. The range of the token starts where the token began.
   */
  private def appendKeyToken(kind: TokenKind, range: Range): Unit = {
    if (ctx.allowSimpleKey) {
      ctx.saveSimpleKey(range.startOffset, range.startLine, range.startColumn)
    }
    ctx.allowSimpleKey = false
    ctx.tokens.append(kind, range)
  }

  private def appendNextTokens(): Unit = {
    scanTokens()
    if (comments && ctx.tokens.nonEmpty) noteNodeEnd(ctx.tokens.last)
  }

  // the line on which the last scalar, alias or flow collection ended (comments on only): a
  // comment on that line, after it, is an inline comment of that node
  private var lastNodeEndLine = -1

  private def noteNodeEnd(kind: TokenKind): Unit =
    kind match {
      case _: Scalar | _: Alias | FlowSequenceEnd | FlowMappingEnd =>
        // a scalar that went on to the next line has consumed its line break: not part of it
        var l = in.line
        var k = 1
        while (l > 0 && Chars.isBreak(in.peekBack(k))) {
          val c = in.peekBack(k)
          if (c == '\n' || (c == '\r' && (k == 1 || in.peekBack(k - 1) != '\n'))) l -= 1
          k += 1
        }
        lastNodeEndLine = l
      case _ =>
    }

  // One method per kind of token: C2 stops inlining in a method that has grown too large, and then
  // leaves calls in the paths of the common tokens.
  private def scanTokens(): Unit = {
    skipUntilNextToken()
    ctx.dropStaleSimpleKeys()
    ctx.closeBlocks(in.column)
    (in.peek(): @switch) match {
      case '[' =>
        if (ctx.allowSimpleKey) ctx.saveSimpleKey(in.offset, in.line, in.column)
        in.skipCharacter()
        ctx.enterFlowSequence
        ctx.allowKeys()
        ctx.append(FlowSequenceStart)
      case ']' =>
        in.skipCharacter()
        ctx.removeSimpleKey()
        ctx.leaveFlowSequence
        ctx.allowSimpleKey = false
        ctx.append(FlowSequenceEnd)
        ctx.jsonLikeTokens = ctx.tokensScanned
      case '{' =>
        if (ctx.allowSimpleKey) ctx.saveSimpleKey(in.offset, in.line, in.column)
        in.skipCharacter()
        ctx.enterFlowMapping
        ctx.allowKeys()
        ctx.append(FlowMappingStart)
      case '}' =>
        in.skipCharacter()
        ctx.removeSimpleKey()
        ctx.leaveFlowMapping
        ctx.allowSimpleKey = false
        ctx.append(FlowMappingEnd)
        ctx.jsonLikeTokens = ctx.tokensScanned
      case '&' =>
        val range = in.range
        appendKeyToken(new Anchor(scanAnchorName()), range)
      case '!' =>
        val range = in.range
        val tag   = new Tag(scanTag())
        appendKeyToken(tag, range)
      case '%'  => scanDirective()
      case '"'  => appendQuotedScalar(ScalarStyle.DoubleQuoted)
      case '\'' => appendQuotedScalar(ScalarStyle.SingleQuoted)
      case '|'  => scanBlockScalar(folded = false)
      case '>'  => scanBlockScalar(folded = true)
      case '*' =>
        val range = in.range
        appendKeyToken(new Alias(scanAnchorName()), range)
      case ',' =>
        in.skipCharacter()
        ctx.removeSimpleKey()
        ctx.inExplicitFlowKey = false
        ctx.allowKeys()
        ctx.append(Comma)
      case EOF =>
        ctx.clearSimpleKeys()
        ctx.allowSimpleKey = false
        ctx.closeBlocks(-1)
        ctx.append(StreamEnd)
      case ':' => if (isValueIndicator) scanValueIndicator() else appendPlainScalar()
      case '?' =>
        if (in.isNextBlankOrEnd) scanKeyIndicator()
        else if (ctx.isInFlowCollection && Chars.isFlowIndicator(in.peek(1))) {
          // neither an indicator, which needs a blank after it, nor the start of a plain scalar
          throw ScannerError.from(
            in.range,
            "A '?' in a flow collection must be followed by a blank"
          )
        } else appendPlainScalar()
      case '-' =>
        if (in.column == 0 && isDocumentStart) {
          documentStartLine = in.line
          in.skipN(if (in.peek(3) == EOF) 3 else 4)
          ctx.appendDocumentMarker(DocumentStart)
        } else if (
          ctx.isInFlowCollection && (in.isNextBlankOrEnd || Chars.isFlowIndicator(in.peek(1)))
        ) {
          // `-` starts a plain scalar only when a plain character follows (YAML 1.2.2, 7.3.3)
          throw ScannerError.from(in.range, "A '-' in a flow collection must be part of a scalar")
        } else if (in.isNextBlankOrEnd) scanSequenceIndicator()
        else appendPlainScalar()
      case '.' => if (in.column == 0 && isDocumentEnd) scanDocumentEnd() else appendPlainScalar()
      case c @ ('@' | '`') =>
        // reserved indicators: they cannot start a plain scalar (YAML 1.2.2, 5.3)
        throw ScannerError.from(in.range, s"'${c.toChar}' is reserved and cannot start a node")
      case _ => appendPlainScalar()
    }
  }

  private def appendPlainScalar(): Unit = {
    val offset = in.offset
    val line   = in.line
    val column = in.column
    val scalar = Scalar(scanPlainScalar(), ScalarStyle.Plain)
    val range  = in.rangeFrom(offset, line, column)
    // in a block collection the scalar stops at a `:` only when that is the value indicator
    if (
      ctx.allowSimpleKey && in.line == line && in.peek() == ':' && ctx.isInBlockCollection &&
      ctx.mayBeSimpleKey(offset)
    ) appendBlockKey(scalar, range)
    else {
      appendKeyToken(scalar, range)
      // a scalar that ended on a later line has consumed the line break
      if (in.line != line) ctx.allowKeys()
    }
  }

  /**
   * A plain scalar that is a key of a block mapping, `key:`, with the cursor on the `:`. It has
   * the effect of `appendKeyToken` and of `scanValueIndicator` after it, but knows that the scalar
   * is a key before it goes into the queue, so nothing has to be put in front of it.
   */
  private def appendBlockKey(scalar: Scalar, range: Range): Unit = {
    ctx.removeSimpleKey()
    if (comments) noteNodeEnd(scalar)
    in.skipCharacter() // skip ':'
    val column = range.startColumn
    if (ctx.indent < column) {
      checkMayOpenBlockMapping(range.startLine)
      ctx.addIndent(column)
      ctx.tokens.append(MappingStart, range.startOffset, range.startLine, column)
    }
    ctx.append(MappingKey)
    ctx.tokens.append(scalar, range)
    ctx.append(MappingValue)
    ctx.allowSimpleKey = false
  }

  // the cursor is after the `:` of a key on line `keyLine`
  private def checkMayOpenBlockMapping(keyLine: Int): Unit =
    if (keyLine == documentStartLine) {
      throw ScannerError.from(
        "Block mapping is not allowed on the document start line",
        new Token(MappingValue, in.range)
      )
    }

  // the cursor is on the `:` of a value
  private def scanValueIndicator(): Unit = {
    val explicitValue = !ctx.hasSimpleKey && ctx.isInBlockCollection
    if (explicitValue) {
      // The value of an explicit key, on a line of its own (the parser checks that there
      // is a key to go with it).
      if (!ctx.allowSimpleKey) {
        throw ScannerError.from(in.range, "Not found expected key for value")
      }
      openBlockMapping()
    }
    in.skipCharacter() // skip
    // where both the value token and the key token are, which goes in front of the key
    val offset = in.offset
    val line   = in.line
    val column = in.column
    if (explicitValue) allowCompactCollection()
    else {
      if (ctx.hasSimpleKey) {
        val index = ctx.simpleKeyIndex
        ctx.takeSimpleKey()
        ctx.tokens.insert(index, MappingKey, offset, line, column)
        val keyColumn = ctx.simpleKeyColumn
        if (ctx.isInBlockCollection && ctx.indent < keyColumn) {
          val keyLine = ctx.simpleKeyLine
          checkMayOpenBlockMapping(keyLine)
          ctx.addIndent(keyColumn)
          ctx.tokens.insert(index, MappingStart, ctx.simpleKeyOffset, keyLine, keyColumn)
        }
      } else ctx.inExplicitFlowKey = false // the value of a `?` key, or of an empty one
      ctx.allowSimpleKey = false
    }
    ctx.tokens.append(MappingValue, offset, line, column)
  }

  // the cursor is on the `?` of an explicit key
  private def scanKeyIndicator(): Unit = {
    val explicitInExplicit = ctx.isInFlowCollection && ctx.inExplicitFlowKey
    if (!ctx.allowSimpleKey || explicitInExplicit) {
      throw ScannerError.from(in.range, "An explicit key cannot start here")
    }
    if (ctx.isInFlowCollection) {
      // the entry is `? key : value`, so what follows is the key and not a pair of its own
      ctx.removeSimpleKey()
      ctx.inExplicitFlowKey = true
      ctx.append(MappingKey)
      in.skipCharacter()
      ctx.allowSimpleKey = false
    } else {
      openBlockMapping()
      ctx.append(MappingKey)
      in.skipCharacter()
      allowCompactCollection()
    }
  }

  // the cursor is on the `-` of an entry of a block sequence
  private def scanSequenceIndicator(): Unit = {
    // when last indent is lesser than current one, it means that this is start of the sequence
    if (ctx.isInBlockCollection && ctx.indent < in.column) {
      ctx.addIndent(in.column)
      ctx.append(SequenceStart)
    }
    if (ctx.isInBlockCollection && !ctx.allowSimpleKey) {
      throw ScannerError.from(in.range, "cannot start sequence")
    }
    ctx.append(SequenceValue)
    in.skipCharacter() // skip '-'
    checkNoTabBeforeNestedSequence()
    ctx.allowKeys() // `- a: b` starts a mapping on the same line
  }

  private def scanDocumentEnd(): Unit = {
    in.skipN(3)
    var next = in.peek()
    while (next == ' ' || next == '\t') {
      in.skipCharacter()
      next = in.peek()
    }
    if (next != '#' && next != EOF && !in.isNewline) {
      throw ScannerError.from(in.range, "Content is not allowed after document end marker")
    }
    ctx.appendDocumentMarker(DocumentEnd)
  }

  private def scanDirective(): Unit = {
    val range = in.range
    // a directive is a line of its own, before a document (YAML 1.2.2, 6.8)
    if (in.column != 0) {
      throw ScannerError.from(in.range, "'%' cannot start a token here, only a directive line")
    }
    in.skipCharacter() // skip %
    in.peek() match {
      case 'Y' if in.peekN(4) == "YAML" && !Chars.isNsChar(in.peek(4)) =>
        in.skipN(4)
        ctx.tokens.append(scanYamlDirective(), range)
      case 'T' if in.peekN(3) == "TAG" && !Chars.isNsChar(in.peek(3)) =>
        in.skipN(3)

        def parseTagHandle(): TagHandle =
          in.peek(1) match { // peeking next char!! current char is exclamation mark
            case ' ' | '\t' =>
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
              if (in.peek() != '!') {
                throw ScannerError.from(
                  in.range,
                  "Tag handle in TAG directive lacks its end '!'"
                )
              }
              sb.append(in.read())
              new TagHandle.Named(sb.toString)
          }

        def parseTagPrefix(): TagPrefix = {
          skipWhites()
          val c = in.peek()
          if (c == ',') {
            throw ScannerError.from(in.range, "Invalid tag prefix in TAG directive")
          }
          val sb = new java.lang.StringBuilder
          while (Chars.isNsChar(in.peek())) sb.append(in.read())
          val prefix = sb.toString
          if (prefix.isEmpty) {
            throw ScannerError.from(in.range, "TAG directive needs a tag prefix")
          }
          if (c == '!') new TagPrefix.Local(prefix)
          else new TagPrefix.Global(prefix)
        }

        skipWhites()
        if (in.peek() != '!') {
          throw ScannerError.from(in.range, "Tag handle in TAG directive should start with '!'")
        }
        ctx.tokens.append(new TokenKind.TagDirective(parseTagHandle(), parseTagPrefix()), range)
      case c if Chars.isNsChar(c) =>
        // reserved directive: ignored (a processor should warn)
        val name = new java.lang.StringBuilder
        while (Chars.isNsChar(in.peek())) name.append(in.read())
        ctx.tokens.append(new TokenKind.Directive(name.toString, scanDirectiveRest()), range)
      case _ => throw ScannerError.from(in.range, "A directive needs a name after '%'")
    }
  }

  private def appendQuotedScalar(style: ScalarStyle): Unit = {
    val offset = in.offset
    val line   = in.line
    val column = in.column
    in.skipCharacter() // skip the opening quote
    val value = if (style eq ScalarStyle.DoubleQuoted) scanDoubleQuoted() else scanSingleQuoted()
    appendKeyToken(Scalar(value, style), in.rangeFrom(offset, line, column))
    ctx.jsonLikeTokens = ctx.tokensScanned
  }

  /**
   * The end of the run of characters at the cursor that stand for themselves in a quoted scalar
   * and need no check: printable ASCII except the quote and the backslash.
   */
  private def quotedRunEnd(quote: Char): Int = {
    val len = str.length
    var i   = in.offset
    while (
      i < len && {
        val c = str.charAt(i)
        c >= ' ' && c < '\u007f' && c != quote && c != '\\'
      }
    ) i += 1
    i
  }

  // the cursor is after the opening quote, and ends after the closing one
  private def scanDoubleQuoted(): String = {
    val start = in.offset
    val first = quotedRunEnd('"')
    in.skipInLine(first - start)
    if (in.peek() == '"') { // on one line and without escapes: a piece of the input
      in.skipCharacter()
      str.substring(start, first)
    } else {
      val sb = new java.lang.StringBuilder
      sb.append(str, start, first)
      // an escape sequence produces content: whitespace it yields is never folded away
      var trimFloor = 0
      var closed    = false
      while (!closed) {
        in.peek() match {
          case '"' =>
            in.skipCharacter()
            closed = true
          case '\\' =>
            val e = in.peek(1)
            if (e == '\n' || e == '\r') {
              in.skipCharacter() // skip '\'
              foldFlowBreak(sb, trimFloor, escaped = true)
              checkNoDocumentMarkerInQuotedScalar()
            } else {
              readEscape(sb)
              trimFloor = sb.length
            }
          case EOF =>
            throw ScannerError.from(in.range, "Unterminated double quoted scalar")
          case c =>
            if (Chars.isBreak(c)) {
              foldFlowBreak(sb, trimFloor, escaped = false)
              checkNoDocumentMarkerInQuotedScalar()
            } else appendQuotedRun(sb, c, '"')
        }
      }
      sb.toString
    }
  }

  // the cursor is after the opening quote, and ends after the closing one
  private def scanSingleQuoted(): String = {
    val start = in.offset
    val first = quotedRunEnd('\'')
    in.skipInLine(first - start)
    if (in.peek() == '\'' && in.peek(1) != '\'') { // on one line: a piece of the input
      in.skipCharacter()
      str.substring(start, first)
    } else {
      val sb = new java.lang.StringBuilder
      sb.append(str, start, first)
      var closed = false
      while (!closed) {
        in.peek() match {
          case '\'' =>
            if (in.peek(1) == '\'') {
              in.skipN(2)
              sb.append('\'')
            } else {
              in.skipCharacter()
              closed = true
            }
          case EOF =>
            throw ScannerError.from(in.range, "Unterminated single quoted scalar")
          case c =>
            if (Chars.isBreak(c)) {
              foldFlowBreak(sb, 0, escaped = false)
              checkNoDocumentMarkerInQuotedScalar()
            } else appendQuotedRun(sb, c, '\'')
        }
      }
      sb.toString
    }
  }

  // `c`, the character at the cursor, and the run after it; the reader checks that it is printable
  private def appendQuotedRun(sb: java.lang.StringBuilder, c: Int, quote: Char): Unit = {
    in.skipCharacter()
    sb.append(c.toChar)
    val from  = in.offset
    val until = quotedRunEnd(quote)
    if (until > from) {
      sb.append(str, from, until)
      in.skipInLine(until - from)
    }
  }

  /**
   * The value of a plain scalar; the cursor is on its first character and ends after it. A scalar
   * that ends with its line has also consumed the line break and the empty lines after it, which
   * had to be passed over to see whether it goes on. Most scalars are on one line: those are cut
   * out of the input, without a builder.
   */
  private def scanPlainScalar(): String = {
    val from = in.offset
    skipPlainLine()
    val end = trimmedEnd(from, in.offset)
    if (!in.isNewline) str.substring(from, end)
    else {
      var breakAt    = in.offset
      var breakLine  = in.line
      var emptyLines = skipFlowBreak(quoted = false)
      if (!continuesPlain) {
        if (comments) recordConsumedBlankLines(breakAt, breakLine)
        str.substring(from, end)
      } else {
        val sb = new java.lang.StringBuilder
        sb.append(str, from, end)
        while ({
          val lineFrom = in.offset
          skipPlainLine()
          val lineEnd = trimmedEnd(lineFrom, in.offset)
          // nothing: an indicator, such as the `:` of a value, comes right at the start of the line
          if (lineEnd > lineFrom) {
            if (emptyLines == 0) sb.append(' ') else appendLineFeeds(sb, emptyLines)
            sb.append(str, lineFrom, lineEnd)
          }
          in.isNewline && {
            breakAt = in.offset
            breakLine = in.line
            emptyLines = skipFlowBreak(quoted = false)
            continuesPlain || {
              if (comments) recordConsumedBlankLines(breakAt, breakLine)
              false
            }
          }
        }) {}
        sb.toString
      }
    }
  }

  // after a line break in a plain scalar: a comment or less indentation ends it
  private def continuesPlain: Boolean =
    in.column > ctx.indent && !in.isEnd && in.peek() != '#'

  // `until` without the white space before it (not below `from`)
  private def trimmedEnd(from: Int, until: Int): Int = {
    var end = until
    while (end > from && Chars.isWhite(str.charAt(end - 1))) end -= 1
    end
  }

  /**
   * Skips the characters of a plain scalar up to the end of the line or of the scalar. Most
   * characters of a document go by here. The inner loop has one test for all the ones that never
   * end a scalar, and the space is one of them: what ends a scalar is a `#` after white space, and
   * it is cheaper to look back from the few `#` than ahead from every space.
   */
  private def skipPlainLine(): Unit =
    // a document marker ends the scalar; it can only be at the start of the line
    if (!isDocumentMarker) {
      val inFlow = ctx.isInFlowCollection
      val from   = in.offset
      val len    = str.length
      var i      = from
      var ended  = false
      while (!ended) {
        while (
          i < len && {
            val c = str.charAt(i)
            c >= ' ' && c < '\u007f' && c != ':' && c != '#' &&
            !(inFlow && (c == ',' || c == ']' || c == '}'))
          }
        ) i += 1
        if (i >= len) ended = true
        else {
          val c = str.charAt(i)
          if (c == ':') {
            val next = if (i + 1 < len) str.charAt(i + 1).toInt else EOF
            if (Chars.isBlankOrEnd(next) || inFlow && Chars.isFlowIndicator(next)) ended = true
            else i += 1
          } else if (Chars.isBreak(c)) ended = true
          else if (c == '#') {
            if (i > from && Chars.isWhite(str.charAt(i - 1))) {
              i -= 1 // the scalar ends before the white space character in front of the `#`
              ended = true
            } else i += 1
          } else if (c == '\t') i += 1
          else if (inFlow && !ctx.isAllowedSpecialCharacter(c)) ended = true
          else { // not ASCII, or a control character: the reader checks that it is printable
            in.skipInLine(i - in.offset)
            in.skipCharacter()
            i += 1
          }
        }
      }
      in.skipInLine(i - in.offset)
    }

  /** The cursor is on a `?` or a `:` that starts an entry: a deeper one starts a block mapping. */
  private def openBlockMapping(): Unit =
    if (ctx.indent < in.column) {
      if (in.line == documentStartLine) {
        throw ScannerError.from(
          in.range,
          "Block mapping is not allowed on the document start line"
        )
      }
      ctx.addIndent(in.column)
      ctx.append(MappingStart)
    }

  /**
   * After the `?` or the `:` of an explicit entry a collection may start on the same line
   * (`? - a`, `: b: c`). The white space before it is its indentation, so it holds no tab
   * (YAML 1.2.2, 8.2.1, s-l+block-indented).
   */
  private def allowCompactCollection(): Unit = {
    var k      = 0
    var sawTab = false
    while (Chars.isWhite(in.peek(k))) {
      if (in.peek(k) == '\t') sawTab = true
      k += 1
    }
    ctx.allowSimpleKey = !sawTab
  }

  /**
   * The cursor is on a `:`. It is the value indicator when a blank, the end of the input, or (in a
   * flow collection) a flow indicator follows, and in a flow collection also after a quoted
   * scalar or a flow collection; otherwise it starts a plain scalar (`::vector`, `[:x]`).
   */
  private def isValueIndicator: Boolean =
    in.isNextBlankOrEnd ||
      ctx.isInFlowCollection && (Chars.isFlowIndicator(in.peek(1)) || ctx.afterJsonLike)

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

  /**
   * A tag property (YAML 1.2.2, 6.9.1): verbatim `!<...>`, delivered as it is without the
   * wrapper, a shorthand `!suffix`, `!!suffix` or `!handle!suffix`, or the non-specific `!`. The
   * cursor is on the `!`. A tag ends at white space, at the end of the input and, in a flow
   * collection, at a `,` or a closing bracket.
   */
  private def scanTag(): TagValue = {
    in.skipCharacter() // skip first '!'
    val c = in.peek()
    if (c == '<') {
      in.skipCharacter()
      val sb = new java.lang.StringBuilder
      while ({
        val c = in.peek()
        c != '>' && Chars.isNsChar(c)
      }) sb.append(in.read())
      if (in.peek() != '>') {
        throw ScannerError.from(in.range, "Lacks '>' which closes verbatim tag attribute")
      }
      in.skipCharacter()
      val tag = sb.toString
      if (tag.isEmpty || tag == "!") {
        throw ScannerError.from(in.range, "A verbatim tag must be a URI or a local tag")
      }
      if (!isTagEnd(in.peek())) {
        throw ScannerError.from(in.range, "A tag must be separated from what follows it")
      }
      new TagValue.Verbatim(tag)
    } else if (c == '!') {
      in.skipCharacter()
      new TagValue.Shorthand(TagHandle.Secondary, scanTagSuffix())
    } else if (isTagEnd(c)) TagValue.NonSpecific
    else {
      // `!name!` is a handle, `!name` is a suffix of the primary handle
      var n = 1
      while (Chars.isNsAnchorChar(in.peek(n)) && in.peek(n) != '!') n += 1
      if (in.peek(n) == '!') {
        val handle = "!" + in.peekN(n + 1)
        in.skipN(n + 1)
        new TagValue.Shorthand(new TagHandle.Named(handle), scanTagSuffix())
      } else new TagValue.Shorthand(TagHandle.Primary, scanTagSuffix())
    }
  }

  private def isTagEnd(c: Int): Boolean =
    Chars.isBlankOrEnd(c) || ctx.isInFlowCollection && (c == ',' || c == ']' || c == '}')

  // ns-tag-char+, with the percent escapes decoded
  private def scanTagSuffix(): String = {
    val sb = new java.lang.StringBuilder
    while (!isTagEnd(in.peek())) {
      if (Chars.isFlowIndicator(in.peek())) {
        throw ScannerError.from(in.range, "Invalid character in tag")
      }
      sb.append(in.read())
    }
    if (sb.length == 0) throw ScannerError.from(in.range, "A tag needs a name after its handle")
    try UrlDecoder.decode(sb.toString)
    catch {
      case _: IllegalArgumentException =>
        throw ScannerError.from(in.range, "Invalid percent-encoding in tag")
    }
  }

  // the name of an anchor or an alias; the cursor is on the `&` or the `*`
  private def scanAnchorName(): String = {
    in.skipCharacter()
    val sb = new java.lang.StringBuilder
    while (Chars.isNsAnchorChar(in.peek())) sb.append(in.read())
    sb.toString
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
      if (comments) recordComment()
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

  private def parseIndentationIndicator(): Option[Int] = {
    val c = in.peek()
    if (c >= '1' && c <= '9') {
      in.skipCharacter()
      new Some(c - '0')
    } else None
  }

  /** The rest of a directive line: white space, then optionally a comment (the `#` after a blank). */
  private def scanDirectiveRest(): String = {
    val sb = new java.lang.StringBuilder
    while (!in.isEnd && !in.isNewline) {
      val c = in.peek()
      if (c == '#' && Chars.isWhite(in.peekBack(1))) {
        if (comments) recordComment()
        while (!in.isEnd && !in.isNewline) in.skipCharacter()
      } else sb.append(in.read())
    }
    sb.toString.trim
  }

  /** `%YAML 1.2`: the cursor is just after the name; a version `major.minor` is required. */
  private def scanYamlDirective(): TokenKind.Directive = {
    val at = in.range
    in.skipWhitespaces()
    var major = 0
    var minor = 0
    def digits(): Int = {
      var n      = 0
      var number = 0
      while (in.peek() >= '0' && in.peek() <= '9') {
        number = Math.min(number * 10 + (in.read() - '0'), 1000000)
        n += 1
      }
      if (n == 0) throw ScannerError.from(at, "%YAML needs a version like 1.2")
      number
    }
    major = digits()
    if (in.peek() != '.') throw ScannerError.from(at, "%YAML needs a version like 1.2")
    in.skipCharacter()
    minor = digits()
    // any 1.x is read as 1.2 (there is no way to warn about a later one, see `parseYaml`),
    // another major version is an error
    if (major != 1) throw ScannerError.from(at, s"Unsupported YAML version $major.$minor")
    val rest = scanDirectiveRest()
    if (rest.nonEmpty) throw ScannerError.from(at, "Unexpected content after the %YAML version")
    new TokenKind.Directive("YAML", s"$major.$minor")
  }

  def skipUntilNextToken(): Unit = {
    var c           = 0
    var passedBreak = false
    while ({
      c = in.peek()
      if (c == '#') {
        checkCommentSeparated()
        if (comments) recordComment()
        skipComment()
        c = in.peek()
      }
      Chars.isWhite(c) || Chars.isBreak(c)
    }) {
      if (c == '\t') checkTabIndent(allowComment = true)
      else if (Chars.isBreak(c)) {
        if (comments) recordBlankLine()
        ctx.allowKeys()
        passedBreak = true
      }
      in.skipCharacter()
      skipSpaces()
    }
    // the lines of a flow collection are indented more than the block node that holds it
    if (passedBreak && ctx.isInFlowCollection && !in.isEnd && in.column <= ctx.indent) {
      throw ScannerError.from(
        in.range,
        "Flow collection lines must be indented more than the enclosing block"
      )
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
   * Block scalars, literal `|` and folded `>` (YAML 1.2.2, 8.1). The cursor is on the indicator.
   *
   * The content is made of the lines indented by at least the content indentation: the
   * indentation indicator added to the indentation of the parent node, or, without an indicator,
   * the indentation of the first line that is not empty. Empty lines (nothing but spaces, up to
   * the content indentation) before it are content, and may not be indented more than it. A
   * line indented less than that, or a document marker, ends the scalar; empty lines before the
   * end are subject to chomping only.
   */
  private def scanBlockScalar(folded: Boolean): Unit = {
    val range = in.range
    in.skipCharacter() // skip | or >
    var indentation       = parseIndentationIndicator()
    val chompingIndicator = parseChompingIndicator()
    if (indentation eq None) indentation = parseIndentationIndicator()
    parseBlockHeader()

    val parentIndent = ctx.indent // -1 at the top level
    var indent = indentation match {
      // at the top level the indicator counts from 0, as in libyaml
      case Some(m) => Math.max(parentIndent, 0) + m
      case _       => -1 // detected from the first line that is not empty
    }
    val len = str.length
    val sb  = new java.lang.StringBuilder
    // the empty lines since the last line with content, as blank lines of the next node (comments on)
    var trailingBlank: List[CommentRecord] = Nil
    var emptyLines                         = 0 // empty lines since the last line with content
    var maxEmptySpaces = 0     // widest of the empty lines before the first line with content
    var hasContent     = false // there is a line with content
    var moreIndented   = false // the last line with content started with white space
    var finalBreak     = false // the last line with content ends with a line break
    var done           = false

    while (!done && !in.isEnd) {
      var spaces = 0
      while (in.peek(spaces) == ' ') spaces += 1
      val next  = in.peek(spaces)
      val blank = next == EOF || Chars.isBreak(next)
      if (spaces == 0 && isDocumentMarker) done = true
      else {
        if (indent < 0 && !blank) { // the first line with content decides the indentation
          if (spaces <= parentIndent) {
            if (next == '\t') {
              throw ScannerError.from(in.range, "Tabs are not allowed as indentation")
            }
            done = true
          } else if (maxEmptySpaces > spaces) {
            throw ScannerError.from(
              in.range,
              "Leading empty lines of a block scalar are indented more than its first line"
            )
          } else indent = spaces
        }
        if (!done) {
          if (indent < 0 || blank && spaces <= indent) { // an empty line
            if (indent < 0) maxEmptySpaces = Math.max(maxEmptySpaces, spaces)
            emptyLines += 1
            if (comments) {
              trailingBlank ::= new CommentRecord(in.offset, in.line, 0, true, false, "")
            }
            skipLine()
          } else if (spaces < indent) done = true // indented less: the scalar has ended
          else {
            // a line with content, which may be nothing but spaces beyond the indentation
            in.skipInLine(indent)
            val from = in.offset
            var end  = from
            while (
              end < len && {
                val ch = str.charAt(end)
                ch != '\n' && ch != '\r'
              }
            ) {
              val ch = str.charAt(end)
              if (ch < ' ' && ch != '\t' || ch >= '\u007f' && !Chars.isPrintable(ch)) {
                in.skipInLine(end - from)
                in.skipCharacter() // reports the character
              }
              end += 1
            }
            val startsWhite = end > from && Chars.isWhite(str.charAt(from))
            if (!hasContent) appendLineFeeds(sb, emptyLines) // leading empty lines are content
            else if (folded && !moreIndented && !startsWhite) {
              if (emptyLines == 0) sb.append(' ') else appendLineFeeds(sb, emptyLines)
            } else appendLineFeeds(sb, emptyLines + 1)
            sb.append(str, from, end)
            hasContent = true
            moreIndented = startsWhite
            emptyLines = 0
            trailingBlank = Nil
            in.skipInLine(end - from)
            if (in.isNewline) {
              in.skipCharacter()
              finalBreak = true
            } else {
              // The end of the input ends the line, but only a line that is nothing but white space
              // counts as having a line break (the yaml-test-suite expects it, L24T/01); text
              // that runs into the end of the input keeps no final line feed, as in other parsers.
              finalBreak = isBlankRange(from, end)
            }
          }
        }
      }
    }

    // the final line break and the empty lines after the last line with content
    chompingIndicator match {
      case Keep =>
        if (hasContent && finalBreak) sb.append('\n')
        appendLineFeeds(sb, emptyLines)
      case Clip  => if (hasContent && finalBreak) sb.append('\n')
      case Strip =>
    }
    // with `keep` the empty lines after the scalar are part of its value
    if (comments && (chompingIndicator ne Keep)) trailingBlank.reverse.foreach(recorded.addLast(_))
    ctx.allowKeys() // the scalar consumed its last line break
    val header = (chompingIndicator match {
      case Clip  => 0
      case Strip => 1
      case Keep  => 2
    }) * 10 + indentation.getOrElse(0)
    ctx.tokens.append(
      Scalar(sb.toString, if (folded) ScalarStyle.Folded else ScalarStyle.Literal, header),
      range
    )
  }

  private def isBlankRange(from: Int, until: Int): Boolean = {
    var i = from
    while (i < until && Chars.isWhite(str.charAt(i))) i += 1
    i == until
  }

  private def appendLineFeeds(sb: java.lang.StringBuilder, n: Int): Unit = {
    var i = 0
    while (i < n) {
      sb.append('\n')
      i += 1
    }
  }

  /** Consumes the rest of the current line and its break. */
  private def skipLine(): Unit = {
    while (!in.isEnd && !in.isNewline) in.skipCharacter()
    if (in.isNewline) in.skipCharacter()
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

  private def skipWhites(): Unit =
    while (Chars.isWhite(in.peek())) in.skipCharacter()

  private def hexValue(c: Int): Int =
    if (c >= '0' && c <= '9') c - '0'
    else if (c >= 'a' && c <= 'f') c - 'a' + 10
    else if (c >= 'A' && c <= 'F') c - 'A' + 10
    else -1

  /**
   * An escape sequence of a double-quoted scalar (YAML 1.2.2, 5.7). The cursor is on the
   * backslash; the character it stands for is appended to `sb`. Anything else after the backslash
   * is an error.
   */
  private def readEscape(sb: java.lang.StringBuilder): Unit = {
    val start = in.range
    val e     = in.peek(1)
    def hex(digits: Int): Int = {
      var code = 0
      var i    = 0
      while (i < digits) {
        val h = hexValue(in.peek(2 + i))
        if (h < 0) throw ScannerError.from(start, "Invalid hexadecimal escape sequence")
        code = (code << 4) | h
        i += 1
      }
      in.skipN(2 + digits)
      code
    }
    e match {
      case 'x' => sb.append(hex(2).toChar)
      case 'u' => sb.append(hex(4).toChar) // a surrogate pair is written as two escapes
      case 'U' =>
        val code = hex(8)
        if (code > 0x10ffff || code >= 0xd800 && code <= 0xdfff) {
          throw ScannerError.from(start, "Invalid Unicode code point in an escape sequence")
        }
        sb.appendCodePoint(code)
      case _ =>
        val c = e match {
          case '0'  => '\u0000'
          case 'a'  => '\u0007'
          case 'b'  => '\b'
          case 't'  => '\t'
          case '\t' => '\t'
          case 'n'  => '\n'
          case 'v'  => '\u000b'
          case 'f'  => '\f'
          case 'r'  => '\r'
          case 'e'  => '\u001b'
          case ' '  => ' '
          case '"'  => '"'
          case '/'  => '/'
          case '\\' => '\\'
          case 'N'  => '\u0085'
          case '_'  => '\u00a0'
          case 'L'  => '\u2028'
          case 'P'  => '\u2029'
          case EOF  => throw ScannerError.from(start, "Unterminated double quoted scalar")
          case _    => throw ScannerError.from(start, s"Invalid escape sequence \\${e.toChar}")
        }
        in.skipN(2)
        sb.append(c)
    }
  }

  /**
   * Flow line folding (YAML 1.2.2, 6.5) of single-quoted and double-quoted scalars. The cursor is
   * on a line break inside the scalar. The white space that ended the line is dropped from `sb` (but not below `trimFloor`: what an escape produced stays), the break
   * and the empty lines after it are consumed together with the indentation of the first
   * non-empty line, and the result is one space (no empty line) or one `\n` per empty line. An
   * escaped break (`\` before it) is not content: it yields no space, and the white space before
   * it is kept.
   */
  private def foldFlowBreak(
      sb: java.lang.StringBuilder,
      trimFloor: Int,
      escaped: Boolean
  ): Unit = {
    if (!escaped) {
      var end = sb.length
      while (end > trimFloor && Chars.isWhite(sb.charAt(end - 1))) end -= 1
      sb.setLength(end)
    }
    val emptyLines = skipFlowBreak(quoted = true)
    if (emptyLines == 0) {
      if (!escaped) sb.append(' ')
    } else appendLineFeeds(sb, emptyLines)
  }

  /**
   * Consumes a line break inside a scalar in flow style, the empty lines after it and the
   * indentation of the first line that is not empty; returns the number of empty lines.
   */
  private def skipFlowBreak(quoted: Boolean): Int = {
    in.skipCharacter() // the line break
    var emptyLines = 0
    var continue   = true
    while (continue) {
      skipSpaces()
      if (in.peek() == '\t') checkTabIndent(allowComment = !quoted)
      if (in.isWhite) in.skipCharacter()
      else if (in.isNewline) {
        emptyLines += 1
        in.skipCharacter()
      } else continue = false
    }
    // the lines of a quoted scalar are indented more than the block node that holds it
    if (quoted && in.peek() != EOF && in.column <= ctx.indent) {
      throw ScannerError.from(
        in.range,
        "The lines of a multi-line quoted scalar must be indented more than the enclosing block"
      )
    }
    emptyLines
  }

  /** Skips a run of spaces (never a line break) at the cursor. */
  private def skipSpaces(): Unit = {
    val from = in.offset
    var i    = from
    val len  = str.length
    while (i < len && str.charAt(i) == ' ') i += 1
    if (i > from) in.skipInLine(i - from)
  }

  private def skipComment(): Unit =
    while (in.peek() != EOF && !in.isNewline) in.skipCharacter()
}
