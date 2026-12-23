package org.virtuslab.yaml.internal.load.reader

import org.virtuslab.yaml.Range
import org.virtuslab.yaml.internal.load.reader.token.TokenKind

/**
 * The tokens scanned and not yet handed to the parser. It holds one to three of them nearly all
 * the time, more only while a flow collection can still turn out to be a key, so the tokens are
 * kept next to each other in arrays and moved to the front when they reach the end.
 *
 * A token is its kind and either its range, or only the position of it: the parser does not need
 * the range of an indicator unless something is wrong with it, so that one is made on demand.
 */
private[yaml] final class TokenQueue(reader: Reader) {
  private[this] var kinds     = new Array[TokenKind](16)
  private[this] var ranges    = new Array[Range](16)   // null: made from the position
  private[this] var positions = new Array[Int](16 * 3) // offset, line, column
  private[this] var from      = 0
  private[this] var until     = 0

  def length: Int       = until - from
  def isEmpty: Boolean  = until == from
  def nonEmpty: Boolean = until != from

  /** The kind of the first token; the queue must not be empty. */
  def head: TokenKind = kinds(from)

  /** The range of the first token; the queue must not be empty. */
  def headRange: Range = {
    val range = ranges(from)
    if (range ne null) range
    else {
      val p = from * 3
      reader.rangeAt(positions(p), positions(p + 1), positions(p + 2))
    }
  }

  /** The kind of the last token; the queue must not be empty. */
  def last: TokenKind = kinds(until - 1)

  def append(kind: TokenKind, range: Range): Unit = {
    if (until == kinds.length) makeRoom()
    kinds(until) = kind
    ranges(until) = range
    until += 1
  }

  /** Appends a token with the range (without an end) that starts at the given position. */
  def append(kind: TokenKind, offset: Int, line: Int, column: Int): Unit = {
    append(kind, null)
    setPosition(until - 1, offset, line, column)
  }

  /** Puts a token in front of the one at `index`. */
  def insert(index: Int, kind: TokenKind, offset: Int, line: Int, column: Int): Unit = {
    if (until == kinds.length) makeRoom()
    val at = from + index
    var i  = until
    while (i > at) {
      kinds(i) = kinds(i - 1)
      ranges(i) = ranges(i - 1)
      val p = i * 3
      positions(p) = positions(p - 3)
      positions(p + 1) = positions(p - 2)
      positions(p + 2) = positions(p - 1)
      i -= 1
    }
    kinds(at) = kind
    ranges(at) = null
    setPosition(at, offset, line, column)
    until += 1
  }

  /** Drops the first token; the queue must not be empty. */
  def removeHead(): Unit = {
    kinds(from) = null
    ranges(from) = null
    from += 1
    if (from == until) {
      from = 0
      until = 0
    }
  }

  private def setPosition(i: Int, offset: Int, line: Int, column: Int): Unit = {
    val p = i * 3
    positions(p) = offset
    positions(p + 1) = line
    positions(p + 2) = column
  }

  private def makeRoom(): Unit = {
    val n = until - from
    // copies in any case: this is rare, and leaves no old references behind
    val capacity     = if (n > kinds.length / 2) kinds.length * 2 else kinds.length
    val newKinds     = new Array[TokenKind](capacity)
    val newRanges    = new Array[Range](capacity)
    val newPositions = new Array[Int](capacity * 3)
    System.arraycopy(kinds, from, newKinds, 0, n)
    System.arraycopy(ranges, from, newRanges, 0, n)
    System.arraycopy(positions, from * 3, newPositions, 0, n * 3)
    kinds = newKinds
    ranges = newRanges
    positions = newPositions
    from = 0
    until = n
  }
}
