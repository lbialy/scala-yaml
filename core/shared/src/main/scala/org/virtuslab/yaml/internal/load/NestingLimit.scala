package org.virtuslab.yaml.internal.load

/**
 * How deeply collections may nest: the parser and the composer both stop at this many open
 * collections (snakeyaml's default). It becomes a parse setting later.
 */
private[yaml] object NestingLimit {
  final val Default = 50

  def message(limit: Int): String =
    s"The document is nested more than $limit levels deep (nesting depth limit)"
}
