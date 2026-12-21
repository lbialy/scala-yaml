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
 *    `---` and `...` were written.
 */
final class Presentation private (
    val scalarStyle: Option[ScalarStyle],
    val flow: Boolean,
    val indentation: Option[Int],
    val anchor: Option[String],
    val explicitTag: Boolean,
    val explicitDocumentStart: Boolean,
    val explicitDocumentEnd: Boolean
) {
  def isEmpty: Boolean = this eq Presentation.empty

  def withScalarStyle(style: ScalarStyle): Presentation = copy(scalarStyle = Some(style))
  def withFlow(flow: Boolean): Presentation             = copy(flow = flow)
  def withIndentation(indentation: Int): Presentation   = copy(indentation = Some(indentation))
  def withAnchor(anchor: String): Presentation          = copy(anchor = Some(anchor))
  def withExplicitTag(explicit: Boolean): Presentation  = copy(explicitTag = explicit)
  def withDocumentMarkers(start: Boolean, end: Boolean): Presentation =
    copy(explicitDocumentStart = start, explicitDocumentEnd = end)

  private def copy(
      scalarStyle: Option[ScalarStyle] = scalarStyle,
      flow: Boolean = flow,
      indentation: Option[Int] = indentation,
      anchor: Option[String] = anchor,
      explicitTag: Boolean = explicitTag,
      explicitDocumentStart: Boolean = explicitDocumentStart,
      explicitDocumentEnd: Boolean = explicitDocumentEnd
  ): Presentation =
    new Presentation(
      scalarStyle,
      flow,
      indentation,
      anchor,
      explicitTag,
      explicitDocumentStart,
      explicitDocumentEnd
    )

  override def equals(other: Any): Boolean = other match {
    case that: Presentation =>
      (this eq that) ||
      (scalarStyle == that.scalarStyle && flow == that.flow && indentation == that.indentation &&
        anchor == that.anchor && explicitTag == that.explicitTag &&
        explicitDocumentStart == that.explicitDocumentStart &&
        explicitDocumentEnd == that.explicitDocumentEnd)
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
      Boolean.box(explicitDocumentEnd)
    )

  override def toString: String = {
    val parts = List(
      scalarStyle.map(s => s"style = $s"),
      if (flow) Some("flow") else None,
      indentation.map(i => s"indentation = $i"),
      anchor.map(a => s"anchor = $a"),
      if (explicitTag) Some("explicitTag") else None,
      if (explicitDocumentStart) Some("explicitDocumentStart") else None,
      if (explicitDocumentEnd) Some("explicitDocumentEnd") else None
    ).flatten
    if (parts.isEmpty) "Presentation.empty" else parts.mkString("Presentation(", ", ", ")")
  }
}

object Presentation {

  /** Nothing is known about how the node is written: nodes built in code have this. */
  val empty: Presentation = new Presentation(None, false, None, None, false, false, false)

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
