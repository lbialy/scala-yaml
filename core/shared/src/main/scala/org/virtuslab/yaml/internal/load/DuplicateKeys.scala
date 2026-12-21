package org.virtuslab.yaml.internal.load

import scala.collection.immutable.VectorMap

import org.virtuslab.yaml.ComposerError
import org.virtuslab.yaml.DuplicateKeys
import org.virtuslab.yaml.Node
import org.virtuslab.yaml.Node.{MappingNode, ScalarNode, SequenceNode}
import org.virtuslab.yaml.YamlError

/**
 * Applies `ParseSettings.duplicateKeys` to a composed document. Keys are compared by content
 * (`equals`), so `a` and `"a"` collide. The check is linear in the size of the document: a
 * mapping of up to 8 entries compares pairs, a larger one hashes its keys, and a node that can be
 * reached through an alias (it has an anchor) is looked at once.
 */
private[yaml] object DuplicateKeysCheck {

  private final val PairwiseLimit = 8

  def apply(root: Node, policy: DuplicateKeys): Either[YamlError, Node] =
    policy match {
      case DuplicateKeys.Error =>
        findDuplicate(root, stopAtFirst = true) match {
          case null => Right(root)
          case dup  => Left(error(dup))
        }
      case DuplicateKeys.KeepLast =>
        if (findDuplicate(root, stopAtFirst = false) eq null) Right(root)
        else Right(keepLast(root, new java.util.IdentityHashMap[Node, Node]))
    }

  /** The second of two equal keys in some mapping of the tree, or null. */
  private def findDuplicate(root: Node, stopAtFirst: Boolean): Node = {
    val stack   = new java.util.ArrayDeque[Node]
    var visited = null: java.util.IdentityHashMap[Node, java.lang.Boolean]
    var first   = null: Node
    stack.push(root)
    while (!stack.isEmpty && ((first eq null) || !stopAtFirst)) {
      val node = stack.pop()
      // only an anchored node can be reached twice
      val seen =
        if (node.presentation.anchor.isDefined) {
          if (visited eq null) visited = new java.util.IdentityHashMap
          visited.put(node, java.lang.Boolean.TRUE) ne null
        } else false
      if (!seen) node match {
        case SequenceNode(nodes, _) => nodes.foreach(stack.push)
        case m: MappingNode =>
          val dup = duplicateIn(m)
          if ((dup ne null) && (first eq null)) first = dup
          m.mappings.foreach { case (k, v) => stack.push(k); stack.push(v) }
        case _ =>
      }
    }
    first
  }

  /** The second key of a pair of equal keys in `m`, or null. */
  private def duplicateIn(m: MappingNode): Node = {
    val entries = m.mappings
    val n       = entries.size
    if (n < 2) null
    else if (n <= PairwiseLimit) {
      val keys = new Array[Node](n)
      var i    = 0
      val it   = entries.keysIterator
      while (it.hasNext) {
        val k = it.next()
        var j = 0
        while (j < i) {
          if (keys(j) == k) return k
          j += 1
        }
        keys(i) = k
        i += 1
      }
      null
    } else {
      val seen = new java.util.HashSet[Node](n * 2)
      val it   = entries.keysIterator
      while (it.hasNext) {
        val k = it.next()
        if (!seen.add(k)) return k
      }
      null
    }
  }

  private def error(key: Node): ComposerError = {
    val where = key.pos match {
      case Some(range) =>
        s" at line ${range.start.line}, column ${range.start.column}\n${range.errorMsg}"
      case None => ""
    }
    val shown = key match {
      case ScalarNode(value, _) => s"'$value'"
      case _                    => "(a collection)"
    }
    new ComposerError(
      s"Duplicate key $shown in a mapping$where (set ParseSettings.withDuplicateKeys(DuplicateKeys.KeepLast) to allow it)"
    )
  }

  // --- KeepLast ---

  // Rebuilds the tree, replacing a mapping that has equal keys by one with a single entry per
  // key. A node is rebuilt only when something below it changed; shared (aliased) nodes are
  // rebuilt once. The recursion is as deep as the document is nested, which the nesting limit
  // bounds.
  private def keepLast(node: Node, memo: java.util.IdentityHashMap[Node, Node]): Node = {
    val done = memo.get(node)
    if (done ne null) done
    else {
      val result = node match {
        case s @ SequenceNode(nodes, _) =>
          val rebuilt = nodes.map(keepLast(_, memo))
          if (rebuilt.corresponds(nodes)(_ eq _)) s else s.copy(nodes = rebuilt)
        case m @ MappingNode(entries, _) =>
          val rebuilt = entries.toList.map { case (k, v) => (keepLast(k, memo), keepLast(v, memo)) }
          val unique  = dedupe(rebuilt)
          val same = unique.size == rebuilt.size &&
            rebuilt.corresponds(entries.toList) { case ((k1, v1), (k2, v2)) =>
              (k1 eq k2) && (v1 eq v2)
            }
          if (same) m else m.copy(mappings = unique)
        case other => other
      }
      memo.put(node, result)
      result
    }
  }

  /** One entry per key: the first key (and its position) with the last value. */
  private def dedupe(entries: List[(Node, Node)]): VectorMap[Node, Node] =
    entries.foldLeft(VectorMap.empty[Node, Node]) { case (acc, (k, v)) => acc.updated(k, v) }
}
