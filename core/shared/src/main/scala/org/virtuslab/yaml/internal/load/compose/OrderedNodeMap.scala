package org.virtuslab.yaml.internal.load.compose

import scala.collection.MapFactory
import scala.collection.immutable.{AbstractMap, Map, VectorMap}

import org.virtuslab.yaml.Node

/**
 * The entries of a parsed mapping, in the order they were written, as an immutable `Map`.
 *
 * Building one costs an array of `2 * size` references (keys and values interleaved) and no
 * per-entry objects, which is what the composer needs: most mappings are only iterated. A lookup
 * scans a small mapping and builds a hash index on first use for a large one. Any operation that
 * produces another map (`updated`, `removed`, `filter`, `map`, ...) returns a `VectorMap`, which
 * keeps the order as well.
 *
 * The composer keeps every key it is given, also equal ones (what to do with duplicate keys is a
 * separate decision): iteration shows them all, and a lookup finds the last one.
 */
private[yaml] final class OrderedNodeMap private (
    private val entries: Array[AnyRef], // k0, v0, k1, v1, ...
    private val n: Int
) extends AbstractMap[Node, Node] {

  import OrderedNodeMap.ScanLimit

  // built lazily from `entries`, which never change; published only once it is complete
  @volatile private var index: java.util.HashMap[Node, Node] = null

  private def indexed: java.util.HashMap[Node, Node] = {
    var idx = index
    if (idx eq null) {
      idx = new java.util.HashMap[Node, Node](n * 2)
      var i = 0
      while (i < n) {
        idx.put(entries(2 * i).asInstanceOf[Node], entries(2 * i + 1).asInstanceOf[Node])
        i += 1
      }
      index = idx
    }
    idx
  }

  override def size: Int        = n
  override def knownSize: Int   = n
  override def isEmpty: Boolean = n == 0

  override def get(key: Node): Option[Node] =
    if (n <= ScanLimit) {
      // from the end, so that the last of two equal keys wins, as it does through the index
      var i = n - 1
      while (i >= 0) {
        if (entries(2 * i) == key) return Some(entries(2 * i + 1).asInstanceOf[Node])
        i -= 1
      }
      None
    } else {
      val v = indexed.get(key)
      if (v eq null) None else Some(v)
    }

  override def contains(key: Node): Boolean = get(key).isDefined

  override def iterator: Iterator[(Node, Node)] = new Iterator[(Node, Node)] {
    private var i                 = 0
    override def hasNext: Boolean = i < n
    override def next(): (Node, Node) = {
      if (i >= n) throw new NoSuchElementException("next on empty iterator")
      val kv = (entries(2 * i).asInstanceOf[Node], entries(2 * i + 1).asInstanceOf[Node])
      i += 1
      kv
    }
  }

  override def keysIterator: Iterator[Node]   = iterator.map(_._1)
  override def valuesIterator: Iterator[Node] = iterator.map(_._2)

  override def foreach[U](f: ((Node, Node)) => U): Unit = {
    var i = 0
    while (i < n) {
      f((entries(2 * i).asInstanceOf[Node], entries(2 * i + 1).asInstanceOf[Node]))
      i += 1
    }
  }

  // operations that build another map keep the order with a VectorMap
  override def mapFactory: MapFactory[Map] = VectorMap
  override def empty: Map[Node, Node]      = VectorMap.empty

  override def updated[V1 >: Node](key: Node, value: V1): Map[Node, V1] =
    VectorMap.from(iterator).updated(key, value)

  override def removed(key: Node): Map[Node, Node] =
    VectorMap.from(iterator.filter(_._1 != key))
}

private[yaml] object OrderedNodeMap {

  /** Up to this many entries a lookup scans instead of hashing. */
  private final val ScanLimit = 8

  /** Collects entries in order; `result()` hands the array over without copying when it is full. */
  final class Builder {
    private var arr  = new Array[AnyRef](8)
    private var size = 0

    def addOne(key: Node, value: Node): Unit = {
      if (2 * size == arr.length) arr = java.util.Arrays.copyOf(arr, arr.length * 2)
      arr(2 * size) = key
      arr(2 * size + 1) = value
      size += 1
    }

    def result(): OrderedNodeMap = {
      val exact = if (arr.length == 2 * size) arr else java.util.Arrays.copyOf(arr, 2 * size)
      new OrderedNodeMap(exact, size)
    }
  }
}
