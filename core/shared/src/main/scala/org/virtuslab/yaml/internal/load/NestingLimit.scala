package org.virtuslab.yaml.internal.load

/** The error for a document nested deeper than `ParseSettings.maxNestingDepth`. */
private[yaml] object NestingLimit {
  def message(limit: Int): String =
    s"The document is nested more than $limit levels deep (nesting depth limit)"
}
