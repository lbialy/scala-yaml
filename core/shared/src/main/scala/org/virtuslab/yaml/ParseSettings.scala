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
 * | `maxAliasesForCollections` | 50 (as snakeyaml) | any limit from 0 up             |
 * | `mergeKeys`         | on                     | off (`<<` is an ordinary key, as in the YAML 1.2 core schema) |
 * | `comments`          | off                    | on (comments and blank lines are kept in `Presentation.comments`) |
 */
final class ParseSettings private (
    val maxNestingDepth: Int,
    val duplicateKeys: DuplicateKeys,
    val multipleDocuments: MultipleDocuments,
    val maxAliasesForCollections: Int,
    val comments: Boolean,
    val mergeKeys: Boolean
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

  /**
   * The most aliases that refer to a sequence or a mapping (`*name` where `&name` is on a
   * collection) in one document; a document with more fails. An alias refers to the anchored node
   * itself, so a few of them can describe a structure that is exponentially large when it is
   * walked or written without aliases (a "billion laughs" document). Aliases to scalars are not
   * counted. The default is 50.
   */
  def withMaxAliasesForCollections(max: Int): ParseSettings = {
    require(max >= 0, s"The maximum number of aliases cannot be negative: $max")
    copy(maxAliasesForCollections = max)
  }

  /**
   * Keep comments and blank lines: with `true` the nodes carry them in
   * [[Presentation.comments]] (block comments and blank lines before a node, an inline comment
   * after it, end comments of a collection or document). With `false` (the default) comments are
   * skipped, which costs nothing. The attachment rules are documented in PARSER.md.
   */
  def withComments(on: Boolean): ParseSettings = copy(comments = on)

  /**
   * Whether the merge key `<<` (a YAML 1.1 type that Compose files and CI configurations use) is
   * applied. The default is `true`:
   *
   * {{{
   * defaults: &d {retries: 3, timeout: 10}
   * job:
   *   <<: *d
   *   timeout: 60      # job is {retries: 3, timeout: 60}
   * }}}
   *
   *  - The value of `<<` is a mapping, usually an alias to one, or a sequence of mappings; any other
   *    value is an error.
   *  - A key of the mapping itself wins over a merged one, wherever it stands; in a sequence the
   *    earlier mapping wins. Merged keys are never duplicates; a second `<<` in a mapping is one.
   *  - The merged entries come first, in the order of the merged mappings, then the entries of the
   *    mapping itself in source order.
   *  - The merge key is a plain `<<`, or a scalar tagged `!!merge`; a quoted `"<<"` is an ordinary
   *    key.
   *
   * The node holds the merged mapping, and printing it writes the merged entries, not the `<<`.
   * With `false`, `<<` is an ordinary string key.
   */
  def withMergeKeys(on: Boolean): ParseSettings = copy(mergeKeys = on)

  private def copy(
      maxNestingDepth: Int = maxNestingDepth,
      duplicateKeys: DuplicateKeys = duplicateKeys,
      multipleDocuments: MultipleDocuments = multipleDocuments,
      maxAliasesForCollections: Int = maxAliasesForCollections,
      comments: Boolean = comments,
      mergeKeys: Boolean = mergeKeys
  ): ParseSettings =
    new ParseSettings(
      maxNestingDepth,
      duplicateKeys,
      multipleDocuments,
      maxAliasesForCollections,
      comments,
      mergeKeys
    )

  override def equals(other: Any): Boolean = other match {
    case that: ParseSettings =>
      maxNestingDepth == that.maxNestingDepth && duplicateKeys == that.duplicateKeys &&
      multipleDocuments == that.multipleDocuments &&
      maxAliasesForCollections == that.maxAliasesForCollections && comments == that.comments &&
      mergeKeys == that.mergeKeys
    case _ => false
  }

  override def hashCode: Int = java.util.Objects.hash(
    Int.box(maxNestingDepth),
    duplicateKeys,
    multipleDocuments,
    Int.box(maxAliasesForCollections),
    Boolean.box(comments),
    Boolean.box(mergeKeys)
  )

  override def toString: String =
    s"ParseSettings(maxNestingDepth = $maxNestingDepth, duplicateKeys = $duplicateKeys, " +
      s"multipleDocuments = $multipleDocuments, maxAliasesForCollections = $maxAliasesForCollections, " +
      s"comments = $comments, mergeKeys = $mergeKeys)"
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
      multipleDocuments = MultipleDocuments.Error,
      maxAliasesForCollections = 50,
      comments = false,
      mergeKeys = true
    )
}
