package org.virtuslab.yaml

import org.virtuslab.yaml.internal.load.reader.StringReader

final case class Position(
    offset: Int,
    line: Int,
    column: Int
)

/**
 * Where something is in the input. It has the members of a case class with the fields `start`,
 * `input` (the lines of the whole input) and `end`, but it splits the input into lines only when
 * they are asked for: a parsed document has a range per token, and needs the lines for the message
 * of an error only.
 */
final class Range private[yaml] (
    val start: Position,
    private val source: InputLines,
    val end: Option[Position]
) extends Product
    with Serializable {

  def this(start: Position, input: Vector[String], end: Option[Position] = None) =
    this(start, new InputLines(null, input), end)

  /** The lines of the input. */
  def input: Vector[String] = source.lines

  def errorMsg: String = {
    val msg    = input(start.line)
    val spaces = start.column
    s"""|$msg
        |${" " * spaces}^""".stripMargin
  }

  def copy(
      start: Position = this.start,
      input: Vector[String] = null,
      end: Option[Position] = this.end
  ): Range =
    new Range(start, if (input eq null) source else new InputLines(null, input), end)

  def withEndPos(end: Position): Range = new Range(start, source, new Some(end))

  def show: String = s"Position(${start.line}, ${start.column}), offset ${start.offset}"

  override def equals(other: Any): Boolean = other match {
    case that: Range =>
      (this eq that) || (start == that.start && end == that.end &&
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
