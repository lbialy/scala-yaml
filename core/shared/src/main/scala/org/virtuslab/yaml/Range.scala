package org.virtuslab.yaml

import org.virtuslab.yaml.internal.load.reader.StringReader

final case class Position(
    offset: Int,
    line: Int,
    column: Int
)

/**
 * Where something is in the input. It has the members of a case class with the fields `start`,
 * `input` (the lines of the whole input) and `end`, but a parsed document has a range per token,
 * so it is kept small: the two positions are stored as numbers, and the input is split into lines
 * only when the message of an error asks for them.
 */
final class Range private[yaml] (
    private[yaml] val startOffset: Int,
    private[yaml] val startLine: Int,
    private[yaml] val startColumn: Int,
    private val source: InputLines,
    private val endOffset: Int, // Range.NoEnd when there is no end
    private val endLine: Int,
    private val endColumn: Int
) extends Product
    with Serializable {

  private def this(start: Position, source: InputLines, end: Option[Position]) =
    this(
      start.offset,
      start.line,
      start.column,
      source,
      if (end.isDefined) end.get.offset else Range.NoEnd,
      if (end.isDefined) end.get.line else 0,
      if (end.isDefined) end.get.column else 0
    )

  def this(start: Position, input: Vector[String], end: Option[Position] = None) =
    this(start, new InputLines(null, input), end)

  def start: Position = new Position(startOffset, startLine, startColumn)

  def end: Option[Position] =
    if (endOffset == Range.NoEnd) None else new Some(new Position(endOffset, endLine, endColumn))

  /** The lines of the input. */
  def input: Vector[String] = source.lines

  def errorMsg: String = {
    val msg    = input(startLine)
    val spaces = startColumn
    // the same text as the template, which `stripMargin` has to scan line by line; only a line with a
    // margin character of its own needs it
    if (msg.indexOf('|') < 0) msg + "\n" + " " * spaces + "^"
    else
      s"""|$msg
          |${" " * spaces}^""".stripMargin
  }

  def copy(
      start: Position = this.start,
      input: Vector[String] = null,
      end: Option[Position] = this.end
  ): Range =
    new Range(start, if (input eq null) source else new InputLines(null, input), end)

  def withEndPos(end: Position): Range =
    new Range(
      startOffset,
      startLine,
      startColumn,
      source,
      end.offset,
      end.line,
      end.column
    )

  def show: String = s"Position($startLine, $startColumn), offset $startOffset"

  override def equals(other: Any): Boolean = other match {
    case that: Range =>
      (this eq that) || (startOffset == that.startOffset && startLine == that.startLine &&
        startColumn == that.startColumn && endOffset == that.endOffset &&
        endLine == that.endLine && endColumn == that.endColumn &&
        ((source eq that.source) || input == that.input))
    case _ => false
  }

  // Hashing the whole input on every call would make hashing a node (and so building a hash-based
  // mapping) cost as much as the document is long. Equal ranges have equal positions, so hashing
  // the positions alone is consistent with equals.
  override def hashCode: Int = 31 * start.hashCode + end.hashCode

  override def canEqual(other: Any): Boolean = other.isInstanceOf[Range]
  override def productPrefix: String         = "Range"
  override def productArity: Int             = 3
  override def productElement(n: Int): Any = n match {
    case 0 => start
    case 1 => input
    case 2 => end
    case _ => throw new IndexOutOfBoundsException(n.toString)
  }
  override def productElementName(n: Int): String = n match {
    case 0 => "start"
    case 1 => "input"
    case 2 => "end"
    case _ => throw new IndexOutOfBoundsException(n.toString)
  }
  override def toString: String = s"Range($start,$input,$end)"
}

object Range {
  // no position of an input is negative
  private[yaml] final val NoEnd = Int.MinValue

  def apply(start: Position, input: Vector[String], end: Option[Position] = None): Range =
    new Range(start, input, end)

  def unapply(range: Range): Some[(Position, Vector[String], Option[Position])] =
    Some((range.start, range.input, range.end))
}

/** The lines of an input: split from `text` on first use, unless they are known. */
private[yaml] final class InputLines(text: String, known: Vector[String]) extends Serializable {
  // Vector is immutable and the split always gives the same lines, so a race only repeats the work
  @volatile private var split: Vector[String] = known

  def lines: Vector[String] = {
    if (split eq null) split = StringReader.splitLines(text)
    split
  }
}
