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
 * | Option              | Default                | Alternatives                       |
 * |---------------------|------------------------|------------------------------------|
 * | `maxNestingDepth`   | 50 (as snakeyaml)      | any limit from 0 up                |
 * | `duplicateKeys`     | [[DuplicateKeys.Error]]  | [[DuplicateKeys.KeepLast]]         |
 * | `multipleDocuments` | [[MultipleDocuments.Error]] | `KeepFirst`, `KeepLast`        |
 */
final class ParseSettings private (
    val maxNestingDepth: Int,
    val duplicateKeys: DuplicateKeys,
    val multipleDocuments: MultipleDocuments
) {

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

  /**
   * What to do when a mapping has the same key twice (YAML requires keys to be unique). Keys are
   * compared by content, so `a` and `"a"` are the same key. The default is
   * [[DuplicateKeys.Error]]: parsing fails with an error that points at the second key.
   */
  def withDuplicateKeys(policy: DuplicateKeys): ParseSettings = copy(duplicateKeys = policy)

  /**
   * What [[parseYaml]] (and so `decodeYaml` and `as`) does with a stream of several documents.
   * The default is [[MultipleDocuments.Error]], whose message points to [[parseManyYamls]].
   * [[parseManyYamls]] always returns every document and ignores this option.
   */
  def withMultipleDocuments(policy: MultipleDocuments): ParseSettings =
    copy(multipleDocuments = policy)

  private def copy(
      maxNestingDepth: Int = maxNestingDepth,
      duplicateKeys: DuplicateKeys = duplicateKeys,
      multipleDocuments: MultipleDocuments = multipleDocuments
  ): ParseSettings =
    new ParseSettings(maxNestingDepth, duplicateKeys, multipleDocuments)

  override def equals(other: Any): Boolean = other match {
    case that: ParseSettings =>
      maxNestingDepth == that.maxNestingDepth && duplicateKeys == that.duplicateKeys &&
      multipleDocuments == that.multipleDocuments
    case _ => false
  }

  override def hashCode: Int = java.util.Objects.hash(
    Int.box(maxNestingDepth),
    duplicateKeys,
    multipleDocuments
  )

  override def toString: String =
    s"ParseSettings(maxNestingDepth = $maxNestingDepth, duplicateKeys = $duplicateKeys, multipleDocuments = $multipleDocuments)"
}

/** What to do with a mapping that has the same key twice; see [[ParseSettings.withDuplicateKeys]]. */
sealed abstract class DuplicateKeys
object DuplicateKeys {

  /** Parsing fails (the default). */
  case object Error extends DuplicateKeys

  /**
   * The mapping keeps one entry per key, with the last value, at the position of the first
   * occurrence (as a `Map` does when a key is put twice).
   */
  case object KeepLast extends DuplicateKeys
}

/** What `parseYaml` does with several documents; see [[ParseSettings.withMultipleDocuments]]. */
sealed abstract class MultipleDocuments
object MultipleDocuments {

  /** Parsing fails with a message that points to `parseManyYamls` (the default). */
  case object Error extends MultipleDocuments

  /** The first document is the result; the rest is not looked at. */
  case object KeepFirst extends MultipleDocuments

  /** The last document is the result. */
  case object KeepLast extends MultipleDocuments
}

object ParseSettings {

  /** The defaults documented on [[ParseSettings]]. */
  val default: ParseSettings =
    new ParseSettings(
      maxNestingDepth = 50,
      duplicateKeys = DuplicateKeys.Error,
      multipleDocuments = MultipleDocuments.Error
    )
}
