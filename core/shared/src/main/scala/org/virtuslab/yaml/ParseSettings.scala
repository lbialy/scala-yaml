package org.virtuslab.yaml

/**
 * Options of the parsing step (text to [[Node]]), as opposed to [[LoadSettings]], which are about
 * constructing Scala values from nodes.
 *
 * It is passed as an implicit parameter with a default to [[parseYaml]], [[parseManyYamls]],
 * `decodeYaml`, `decodeManyYamls` and the `as` / `asMany` extensions on strings, so callers that
 * pass nothing get [[ParseSettings.default]]:
 *
 * {{{
 * parseYaml(text)                                          // defaults
 * parseYaml(text)(ParseSettings.default.withMaxNestingDepth(200))
 *
 * implicit val settings: ParseSettings = ParseSettings.default.withMaxNestingDepth(200)
 * parseYaml(text)                                          // uses the implicit one
 * }}}
 *
 * The class is final with `withX` methods rather than a case class, so that options can be added
 * without breaking binary compatibility.
 *
 * | Option                | Default | Alternatives |
 * |-----------------------|---------|--------------|
 * | `maxNestingDepth`     | 50 (as snakeyaml) | any limit from 0 up |
 */
final class ParseSettings private (val maxNestingDepth: Int) {

  /**
   * The most collections (block or flow, sequences or mappings) that may be open at once. A
   * document nested deeper fails with a [[YamlError]]; scalars do not count. The default is 50.
   *
   * Parsing and composing keep their state on the heap, so a high limit does not overflow the
   * stack there, but code that walks the resulting [[Node]] recursively (equality, printing,
   * decoders) does use the stack in proportion to the depth.
   */
  def withMaxNestingDepth(depth: Int): ParseSettings = {
    require(depth >= 0, s"The maximum nesting depth cannot be negative: $depth")
    copy(maxNestingDepth = depth)
  }

  private def copy(maxNestingDepth: Int = maxNestingDepth): ParseSettings =
    new ParseSettings(maxNestingDepth)

  override def equals(other: Any): Boolean = other match {
    case that: ParseSettings => maxNestingDepth == that.maxNestingDepth
    case _                   => false
  }

  override def hashCode: Int = maxNestingDepth

  override def toString: String = s"ParseSettings(maxNestingDepth = $maxNestingDepth)"
}

object ParseSettings {

  /** The defaults documented on [[ParseSettings]]. */
  val default: ParseSettings = new ParseSettings(maxNestingDepth = 50)
}
