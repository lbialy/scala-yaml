package org.virtuslab.yaml

final case class Position(
    offset: Int,
    line: Int,
    column: Int
)

final case class Range(
    start: Position,
    input: Vector[String],
    end: Option[Position] = None
) {
  def errorMsg: String = {
    val msg    = input(start.line)
    val spaces = start.column
    s"""|$msg
        |${" " * spaces}^""".stripMargin
  }

  // The generated hashCode would hash the whole input on every call, which makes hashing a node
  // (and so building a hash-based mapping) cost as much as the document is long. Equal ranges
  // have equal positions, so hashing the positions alone is consistent with equals.
  override def hashCode: Int = 31 * start.hashCode + end.hashCode

  def withEndPos(end: Position): Range =
    copy(
      end = Some(end)
    )

  def show: String = s"Position(${start.line}, ${start.column}), offset ${start.offset}"
}
