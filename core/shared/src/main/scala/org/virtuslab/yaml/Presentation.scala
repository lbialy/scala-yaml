package org.virtuslab.yaml

/** How a block scalar's trailing line breaks are kept (the `-` and `+` header indicators). */
sealed abstract class Chomping
object Chomping {

  /** No indicator: one final line break. */
  case object Clip extends Chomping

  /** `-`: no final line break. */
  case object Strip extends Chomping

  /** `+`: every trailing line break. */
  case object Keep extends Chomping
}

/** How a scalar was written. Block scalars carry the header indicators they were written with. */
sealed abstract class ScalarStyle
object ScalarStyle {
  case object Plain        extends ScalarStyle
  case object SingleQuoted extends ScalarStyle
  case object DoubleQuoted extends ScalarStyle

  /**
   * A literal (`|`) or folded (`>`) scalar. `indentation` is the explicit indentation indicator
   * (1 to 9), or 0 when the header has none. There are only a few of these, so they are shared:
   * use `ScalarStyle.Block(...)`, which returns the same instance for the same header.
   */
  final class Block private[yaml] (
      val folded: Boolean,
      val chomping: Chomping,
      val indentation: Int,
      private[yaml] val index: Int
  ) extends ScalarStyle {
    def literal: Boolean = !folded
    override def toString: String = {
      val c = chomping match {
        case Chomping.Clip  => ""
        case Chomping.Strip => "-"
        case Chomping.Keep  => "+"
      }
      s"Block(${if (folded) ">" else "|"}$c${if (indentation == 0) "" else indentation.toString})"
    }
  }

  object Block {
    private val chompings = Array[Chomping](Chomping.Clip, Chomping.Strip, Chomping.Keep)
    // folded (2) x chomping (3) x indentation (0 to 9)
    private val table: Array[Block] = Array.tabulate(2 * 3 * 10) { i =>
      new Block(i / 30 == 1, chompings((i / 10) % 3), i % 10, i)
    }

    private[yaml] def byIndex(i: Int): Block = table(i)

    def apply(folded: Boolean, chomping: Chomping, indentation: Int = 0): Block = {
      require(
        indentation >= 0 && indentation <= 9,
        s"Indentation indicator out of range: $indentation"
      )
      val c = chomping match {
        case Chomping.Clip  => 0
        case Chomping.Strip => 1
        case Chomping.Keep  => 2
      }
      table((if (folded) 30 else 0) + c * 10 + indentation)
    }
  }

  /** `|` without indicators. */
  val Literal: Block = Block(folded = false, Chomping.Clip)

  /** `>` without indicators. */
  val Folded: Block = Block(folded = true, Chomping.Clip)
}

/** The four kinds of comments (the snakeyaml-engine model); see [[Comments]]. */
sealed abstract class CommentKind
object CommentKind {

  /** An own-line comment before a node. */
  case object Block extends CommentKind

  /** A comment after a node, on the same line. */
  case object Inline extends CommentKind

  /** An own-line comment after the last entry of a collection, or after the root of a document. */
  case object End extends CommentKind

  /** An empty line (or one of white space only) between nodes, kept like a comment. */
  case object BlankLine extends CommentKind
}

/**
 * A comment, or a blank line.
 *
 *  - `text`: what follows the `#`, up to the end of the line and exactly as written (`# a` gives
 *    `" a"`, `#` gives `""`); empty for a blank line;
 *  - `column`: the 0-based column of the `#` (the indentation of an own-line comment; for an
 *    inline comment the distance from the end of the node says how it was spaced). 0 for a blank
 *    line.
 */
final class Comment private[yaml] (
    val kind: CommentKind,
    val text: String,
    val column: Int,
    // Written outside the markers of its document: before its `---`, or after the last `...` of
    // the stream. The printer puts it back there; equality ignores it.
    private[yaml] val outside: Boolean
) {
  def this(kind: CommentKind, text: String, column: Int) = this(kind, text, column, false)

  def isBlankLine: Boolean = kind eq CommentKind.BlankLine

  override def equals(other: Any): Boolean = other match {
    case that: Comment => kind == that.kind && text == that.text && column == that.column
    case _             => false
  }
  override def hashCode: Int = java.util.Objects.hash(kind, text, Int.box(column))
  override def toString: String =
    if (isBlankLine) "BlankLine" else s"Comment($kind, #$text, column = $column)"
}

/**
 * The comments of a node (present only when [[ParseSettings.withComments]] is on):
 *
 *  - `block`: the own-line comments and blank lines before the node, in source order (for an
 *    entry of a mapping, the node is the key);
 *  - `inline`: the comment after the node on the line where the node ends;
 *  - `end`: for a collection, the own-line comments and blank lines after its last entry; for the
 *    root of a document, those after it.
 *
 * The rules that decide which node a comment belongs to are in PARSER.md.
 */
final class Comments private (
    val block: List[Comment],
    val inline: Option[Comment],
    val end: List[Comment]
) {
  def isEmpty: Boolean =
    (this eq Comments.empty) || (this.block.isEmpty && this.inline.isEmpty && this.end.isEmpty)

  def withBlock(b: List[Comment]): Comments    = Comments(b, this.inline, this.end)
  def withInline(i: Option[Comment]): Comments = Comments(this.block, i, this.end)
  def withEnd(e: List[Comment]): Comments      = Comments(this.block, this.inline, e)

  override def equals(other: Any): Boolean = other match {
    case that: Comments =>
      this.block == that.block && this.inline == that.inline && this.end == that.end
    case _ => false
  }
  override def hashCode: Int = java.util.Objects.hash(this.block, this.inline, this.end)
  override def toString: String =
    if (isEmpty) "Comments.empty"
    else s"Comments(block = ${this.block}, inline = ${this.inline}, end = ${this.end})"
}

object Comments {
  val empty: Comments = new Comments(Nil, None, Nil)

  def apply(b: List[Comment] = Nil, i: Option[Comment] = None, e: List[Comment] = Nil): Comments =
    if (b.isEmpty && i.isEmpty && e.isEmpty) empty else new Comments(b, i, e)
}

/**
 * How a node was written in the source, so that a printer can write it back the same way. Every
 * node has one; nodes built in code have [[Presentation.empty]], and the printer then chooses.
 * It is ignored by `equals` and `hashCode` of nodes (equality is about content); `Node.sameAs`
 * compares it too.
 *
 * Instances are immutable and mostly shared, so a node costs one reference.
 *
 *  - `scalarStyle`: for scalars, plain, quoted, or block with its header indicators;
 *  - `flow`: for collections, `[a]` / `{a: b}` rather than block style;
 *  - `indentation`: for block collections, the column of the entries relative to the parent
 *    collection's entries. For a block sequence that is a mapping value it is 0 when the sequence
 *    is written at the key's column (`key:⏎- a`) and 2 when indented (`key:⏎  - a`);
 *  - `anchor`: the anchor name (`&name`) written on the node; an alias refers to the same node
 *    object;
 *  - `explicitTag`: the tag was written in the source (`!!str 1`) rather than resolved;
 *  - `explicitDocumentStart`, `explicitDocumentEnd`: on the root node of a document, whether
 *    `---` and `...` were written;
 *  - `comments`: the comments and blank lines of the node (parsing with comments on).
 */
final class Presentation private (
    val scalarStyle: Option[ScalarStyle],
    val flow: Boolean,
    val indentation: Option[Int],
    val anchor: Option[String],
    val explicitTag: Boolean,
    val explicitDocumentStart: Boolean,
    val explicitDocumentEnd: Boolean,
    val comments: Comments
) {
  def isEmpty: Boolean = this eq Presentation.empty

  def withScalarStyle(style: ScalarStyle): Presentation = copy(scalarStyle = Some(style))
  def withFlow(flow: Boolean): Presentation             = copy(flow = flow)
  def withIndentation(indentation: Int): Presentation   = copy(indentation = Some(indentation))
  def withAnchor(anchor: String): Presentation          = copy(anchor = Some(anchor))
  def withExplicitTag(explicit: Boolean): Presentation  = copy(explicitTag = explicit)
  def withDocumentMarkers(start: Boolean, end: Boolean): Presentation =
    copy(explicitDocumentStart = start, explicitDocumentEnd = end)
  def withComments(comments: Comments): Presentation = copy(comments = comments)

  private def copy(
      scalarStyle: Option[ScalarStyle] = scalarStyle,
      flow: Boolean = flow,
      indentation: Option[Int] = indentation,
      anchor: Option[String] = anchor,
      explicitTag: Boolean = explicitTag,
      explicitDocumentStart: Boolean = explicitDocumentStart,
      explicitDocumentEnd: Boolean = explicitDocumentEnd,
      comments: Comments = comments
  ): Presentation =
    new Presentation(
      scalarStyle,
      flow,
      indentation,
      anchor,
      explicitTag,
      explicitDocumentStart,
      explicitDocumentEnd,
      comments
    )

  override def equals(other: Any): Boolean = other match {
    case that: Presentation =>
      (this eq that) ||
      (scalarStyle == that.scalarStyle && flow == that.flow && indentation == that.indentation &&
        anchor == that.anchor && explicitTag == that.explicitTag &&
        explicitDocumentStart == that.explicitDocumentStart &&
        explicitDocumentEnd == that.explicitDocumentEnd && comments == that.comments)
    case _ => false
  }

  override def hashCode: Int =
    java.util.Objects.hash(
      scalarStyle,
      Boolean.box(flow),
      indentation,
      anchor,
      Boolean.box(explicitTag),
      Boolean.box(explicitDocumentStart),
      Boolean.box(explicitDocumentEnd),
      comments
    )

  override def toString: String = {
    val parts = List(
      scalarStyle.map(s => s"style = $s"),
      if (flow) Some("flow") else None,
      indentation.map(i => s"indentation = $i"),
      anchor.map(a => s"anchor = $a"),
      if (explicitTag) Some("explicitTag") else None,
      if (explicitDocumentStart) Some("explicitDocumentStart") else None,
      if (explicitDocumentEnd) Some("explicitDocumentEnd") else None,
      if (comments.isEmpty) None else Some(s"comments = $comments")
    ).flatten
    if (parts.isEmpty) "Presentation.empty" else parts.mkString("Presentation(", ", ", ")")
  }
}

object Presentation {

  /** Nothing is known about how the node is written: nodes built in code have this. */
  val empty: Presentation =
    new Presentation(None, false, None, None, false, false, false, Comments.empty)

  // Shared instances for what the composer sees on nearly every node.
  private val plain        = empty.withScalarStyle(ScalarStyle.Plain)
  private val singleQuoted = empty.withScalarStyle(ScalarStyle.SingleQuoted)
  private val doubleQuoted = empty.withScalarStyle(ScalarStyle.DoubleQuoted)
  private val blocks: Array[Presentation] = Array.tabulate(60) { i =>
    empty.withScalarStyle(ScalarStyle.Block.byIndex(i))
  }
  private val blockCollections: Array[Presentation] =
    Array.tabulate(17)(i => empty.withIndentation(i))
  private val flowCollection: Presentation = empty.withFlow(true)

  /** The shared presentation of a scalar written in `style` with nothing else to say. */
  private[yaml] def scalar(style: ScalarStyle): Presentation = style match {
    case ScalarStyle.Plain        => plain
    case ScalarStyle.SingleQuoted => singleQuoted
    case ScalarStyle.DoubleQuoted => doubleQuoted
    case b: ScalarStyle.Block     => blocks(b.index)
  }

  /** The shared presentation of a flow collection. */
  private[yaml] def flowCollectionPresentation: Presentation = flowCollection

  /** The shared presentation of a block collection whose entries are `indentation` columns in. */
  private[yaml] def blockCollection(indentation: Int): Presentation =
    if (indentation >= 0 && indentation < blockCollections.length) blockCollections(indentation)
    else empty.withIndentation(indentation)
}
