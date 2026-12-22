package org.virtuslab.yaml.internal.load.reader

import org.virtuslab.yaml.InputLines
import org.virtuslab.yaml.Position
import org.virtuslab.yaml.Range
import org.virtuslab.yaml.ScannerError

trait Reader {

  /** Read current character and advance by 1 position. A line break (LF, CR or CRLF) is
    * consumed as a whole and read as `'\n'`. Must not be called at the end of input.
    * @return current character
    */
  def read(): Char

  /** Read a character without advancing
    * @return the character `n` positions ahead, or [[Reader.EOF]] when the input has ended
    */
  def peek(n: Int = 0): Int

  /** The character `n` positions before the cursor, or [[Reader.EOF]] before the start. */
  def peekBack(n: Int): Int

  def line: Int
  def column: Int
  def offset: Int
  def pos: Position
  def range: Range

  /** The range without an end that starts at a position the reader has passed. */
  def rangeAt(offset: Int, line: Int, column: Int): Range

  /** The range from a position the reader has passed up to the cursor. */
  def rangeFrom(offset: Int, line: Int, column: Int): Range

  /** Skips one character, or one whole line break (LF, CR or CRLF). */
  def skipCharacter(): Unit
  def skipN(n: Int): Unit

  /** Skips s-white and line breaks. */
  def skipWhitespaces(): Unit
  def peekN(n: Int): String

  /** Length of the line break starting `n` characters ahead: 0 (none), 1 (LF or lone CR), 2 (CRLF). */
  def breakLength(n: Int = 0): Int

  final def peekNext(): Int = peek(1)

  /** s-white at the cursor */
  final def isWhite: Boolean = Chars.isWhite(peek(0))

  /** The character after the cursor is s-white, a line break or the end of input. */
  final def isNextBlankOrEnd: Boolean = Chars.isBlankOrEnd(peek(1))

  final def isEnd: Boolean     = peek(0) == Reader.EOF
  final def isNewline: Boolean = Chars.isBreak(peek(0))

  /** The line break at the cursor is directly followed by another line break (an empty line). */
  final def isNextNewline: Boolean = {
    val k = breakLength(0)
    k > 0 && breakLength(k) > 0
  }
}

object Reader {
  final val EOF = Chars.EOF
}

private[yaml] class StringReader(in: String) extends Reader {
  private[this] val len = in.length
  var line: Int         = 0
  var column: Int       = 0
  var offset: Int       = 0

  // split into lines only when an error message needs them
  private[this] val lines = new InputLines(in, null)

  override def pos = new Position(offset, line, column)

  override def range = rangeAt(offset, line, column)

  override def rangeAt(offset: Int, line: Int, column: Int): Range =
    new Range(offset, line, column, lines, Range.NoEnd, 0, 0)

  override def rangeFrom(offset: Int, line: Int, column: Int): Range =
    new Range(offset, line, column, lines, this.offset, this.line, this.column)

  override def peek(n: Int = 0): Int = {
    val i = offset + n
    if (i < len) in.charAt(i)
    else Chars.EOF
  }

  override def peekBack(n: Int): Int = {
    val i = offset - n
    if (i >= 0) in.charAt(i)
    else Chars.EOF
  }

  override def breakLength(n: Int = 0): Int = {
    val i = offset + n
    if (i >= len) 0
    else {
      val c = in.charAt(i)
      if (c == '\n') 1
      else if (c == '\r') {
        if (i + 1 < len && in.charAt(i + 1) == '\n') 2 else 1
      } else 0
    }
  }

  override def peekN(n: Int): String = in.substring(offset, Math.min(offset + n, len))

  /**
    * Skips n characters which are known to not contain line breaks.
    */
  def skipInLine(n: Int): Unit = {
    offset += n
    column += n
  }

  override def skipN(n: Int): Unit = {
    val limit = offset + n
    while (offset < limit) skipCharacter()
  }

  /** Consumes the character or line break at `offset`; returns the character it stands for. */
  private def advance(): Char = {
    var i = offset
    val c = in.charAt(i)
    i += 1
    if (c >= ' ' && c < '\u007f' || c == '\t') {
      column += 1
      offset = i
      c
    } else if (c == '\n') {
      column = 0
      line += 1
      offset = i
      '\n'
    } else if (c == '\r') {
      if (i < len && in.charAt(i) == '\n') i += 1
      column = 0
      line += 1
      offset = i
      '\n'
    } else {
      if (!Chars.isPrintable(c)) {
        throw ScannerError.from(
          range,
          s"The character U+${"%04X".format(c.toInt)} is not printable"
        )
      }
      column += 1
      offset = i
      c
    }
  }

  override def skipCharacter(): Unit = advance()

  override def skipWhitespaces(): Unit =
    while (
      offset < len && {
        val c = in.charAt(offset)
        c == ' ' || c == '\t' || c == '\n' || c == '\r'
      }
    ) advance()

  override def read(): Char = advance()
}

private[yaml] object StringReader {

  /**
    * The lines of the input, for error messages. A line ends at LF, at a lone CR, or at the LF of
    * a CRLF pair (the CR stays at the end of its line), so line numbers agree with the reader.
    */
  def splitLines(in: String): Vector[String] =
    if (in.indexOf('\r') < 0) in.split("\n", -1).toVector
    else {
      val b     = Vector.newBuilder[String]
      var start = 0
      var i     = 0
      val len   = in.length
      while (i < len) {
        val c = in.charAt(i)
        if (c == '\n') {
          b += in.substring(start, i)
          start = i + 1
        } else if (c == '\r' && !(i + 1 < len && in.charAt(i + 1) == '\n')) {
          b += in.substring(start, i)
          start = i + 1
        }
        i += 1
      }
      b += in.substring(start, len)
      b.result()
    }
}
