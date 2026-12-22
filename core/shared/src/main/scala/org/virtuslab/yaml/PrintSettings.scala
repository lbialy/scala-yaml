package org.virtuslab.yaml

/**
 * Options of printing ([[Node]] or a Scala value to text), the counterpart of [[ParseSettings]].
 *
 * It is passed as an implicit parameter with a default to the `asYaml` extensions on nodes and on
 * values, so callers that pass nothing get [[PrintSettings.default]]:
 *
 * {{{
 * node.asYaml                                              // defaults
 * node.asYaml(PrintSettings.default.withSourceStyle(false))
 *
 * implicit val settings: PrintSettings = PrintSettings.default.withSourceStyle(false)
 * node.asYaml                                              // uses the implicit one
 * }}}
 *
 * The class is final with `withX` methods rather than a case class, so that options can be added
 * without breaking binary compatibility.
 *
 * | Option        | Default | Alternatives                                                 |
 * |---------------|---------|--------------------------------------------------------------|
 * | `sourceStyle` | on      | off (one layout for every node, whatever its source was like) |
 */
final class PrintSettings private (val sourceStyle: Boolean) {

  /**
   * Whether a parsed node is written in the style of its source. The default is `true`.
   *
   * With `true` the printer follows the [[Presentation]] of each node: quotes, block scalars, flow
   * collections, indentation, `---` and `...`, and comments when they were parsed
   * ([[ParseSettings.withComments]]).
   *
   * With `false` it writes every node as one built in code, which is what scala-yaml 0.3.x did:
   * block collections indented by two (`[]` and `{}` when empty), scalars plain, or in double
   * quotes where a plain one would not read back as the same string, no comments or blank lines
   * and no document markers. To write several documents, put `---` between them.
   *
   * {{{
   * val node = parseYaml("a: [1, 'x']").toOption.get
   * node.asYaml                                              // a: [1, 'x']
   * node.asYaml(PrintSettings.default.withSourceStyle(false))
   * // a:
   * //   - 1
   * //   - x
   * }}}
   *
   * What a node means is kept either way: anchors and aliases, custom tags, and a tag such as
   * `!!float 1` that the plain value would not resolve to. A null is written as `!!null` with
   * `false`, however it was spelled.
   *
   * Nodes built in code have no source style, so they are written the same with both.
   */
  def withSourceStyle(on: Boolean): PrintSettings = new PrintSettings(on)

  override def equals(other: Any): Boolean = other match {
    case that: PrintSettings => sourceStyle == that.sourceStyle
    case _                   => false
  }

  override def hashCode: Int = Boolean.box(sourceStyle).hashCode

  override def toString: String = s"PrintSettings(sourceStyle = $sourceStyle)"
}

object PrintSettings {

  /** The defaults documented on [[PrintSettings]]. */
  val default: PrintSettings = new PrintSettings(sourceStyle = true)
}
