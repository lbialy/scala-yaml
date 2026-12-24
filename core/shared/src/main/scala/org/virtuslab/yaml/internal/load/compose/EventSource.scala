package org.virtuslab.yaml.internal.load.compose

import org.virtuslab.yaml.YamlError
import org.virtuslab.yaml.internal.load.parse.Event
import org.virtuslab.yaml.internal.load.parse.ParserImpl

/**
 * The events a composer reads, in order: those of a finished list, or those of a parser as it
 * produces them, so that a document is composed without keeping all of its events. `null` stands
 * for the end of the events.
 *
 * One final class with a branch rather than a trait with two implementations: the composer calls
 * `next` for every event, and Scala Native does not inline a call through a trait that has two
 * implementations. Composing a list was 9-16% slower on Native that way. The list is matched as
 * `::` for the same reason: `isEmpty`, `head` and `tail` called on a `List` are virtual calls there.
 */
private[yaml] final class EventSource private (
    private[this] var list: List[Event],
    parser: ParserImpl
) {
  // events parsed ahead for `peek`: `ahead(0)` is the next one
  private[this] var ahead      = if (parser eq null) null else new Array[Event](4)
  private[this] var aheadCount = 0

  /** The error of the parser, or null; always null for a list. */
  var failure: YamlError = null

  /** Takes the next event. */
  def next(): Event =
    if (parser eq null)
      list match {
        case cons: ::[Event] =>
          list = cons.tail
          cons.head
        case _ => null
      }
    else if (aheadCount == 0) parse()
    else {
      val event = ahead(0)
      aheadCount -= 1
      System.arraycopy(ahead, 1, ahead, 0, aheadCount)
      ahead(aheadCount) = null
      event
    }

  def skip(): Unit = next()

  /** The event `n` places after the next one, which stays where it is. */
  def peek(n: Int = 0): Event =
    if (parser eq null) {
      var rest = list
      var i    = n
      var cons = null: ::[Event]
      var done = false
      while (!done)
        rest match {
          case c: ::[Event] =>
            if (i == 0) { cons = c; done = true }
            else { rest = c.tail; i -= 1 }
          case _ => done = true
        }
      if (cons eq null) null else cons.head
    } else {
      var ended = false
      while (aheadCount <= n && !ended) {
        val event = parse()
        if (event eq null) ended = true
        else {
          if (aheadCount == ahead.length) ahead = java.util.Arrays.copyOf(ahead, aheadCount * 2)
          ahead(aheadCount) = event
          aheadCount += 1
        }
      }
      if (n < aheadCount) ahead(n) else null
    }

  /**
   * An error of the parser is thrown, and kept in `failure`: it goes before any error of the
   * composer, which may come first when the two take turns.
   */
  private def parse(): Event =
    try parser.nextEventOrNull()
    catch {
      case e: YamlError =>
        failure = e
        throw e
    }

  /** Parses the rest of the input, for its errors only. Does nothing for a list. */
  def drain(): Unit =
    if ((parser ne null) && (failure eq null)) {
      try while (parser.nextEventOrNull() ne null) {}
      catch { case e: YamlError => failure = e }
    }
}

private[yaml] object EventSource {
  def fromList(events: List[Event]): EventSource = new EventSource(events, null)

  def fromParser(parser: ParserImpl): EventSource = new EventSource(Nil, parser)
}
