package org.virtuslab.yaml.internal.load.reader

import org.virtuslab.yaml.internal.load.reader.token.Token

/**
 * The tokens scanned and not yet handed to the parser. It holds one to three of them nearly all
 * the time, more only while a flow collection can still turn out to be a key, so the tokens are
 * kept next to each other in an array and moved to its front when they reach its end.
 */
private[yaml] final class TokenQueue {
  private[this] var items = new Array[Token](16)
  private[this] var from  = 0
  private[this] var until = 0

  def length: Int       = until - from
  def isEmpty: Boolean  = until == from
  def nonEmpty: Boolean = until != from

  /** The first token; the queue must not be empty. */
  def head: Token = items(from)

  /** The last token; the queue must not be empty. */
  def last: Token = items(until - 1)

  def append(token: Token): Unit = {
    if (until == items.length) makeRoom()
    items(until) = token
    until += 1
  }

  def appendAll(tokens: List[Token]): Unit = {
    var rest = tokens
    while (rest ne Nil) {
      append(rest.head)
      rest = rest.tail
    }
  }

  /** Puts a token in front of the one at `index`. */
  def insert(index: Int, token: Token): Unit = {
    if (until == items.length) makeRoom()
    val at = from + index
    var i  = until
    while (i > at) {
      items(i) = items(i - 1)
      i -= 1
    }
    items(at) = token
    until += 1
  }

  /** Takes the first token out; the queue must not be empty. */
  def removeHead(): Token = {
    val token = items(from)
    items(from) = null
    from += 1
    if (from == until) {
      from = 0
      until = 0
    }
    token
  }

  private def makeRoom(): Unit = {
    val n      = until - from
    val target = if (n > items.length / 2) new Array[Token](items.length * 2) else items
    System.arraycopy(items, from, target, 0, n)
    if (target eq items) java.util.Arrays.fill(items.asInstanceOf[Array[AnyRef]], n, until, null)
    items = target
    from = 0
    until = n
  }
}
