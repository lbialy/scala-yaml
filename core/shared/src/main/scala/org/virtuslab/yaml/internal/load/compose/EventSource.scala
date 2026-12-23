package org.virtuslab.yaml.internal.load.compose

import org.virtuslab.yaml.YamlError
import org.virtuslab.yaml.internal.load.parse.Event
import org.virtuslab.yaml.internal.load.parse.ParserImpl

/** The events a composer reads, in order. `null` stands for the end of the events. */
private[yaml] trait EventSource {

  /** Takes the next event. */
  def next(): Event

  /** The event `n` places after the next one, which stays where it is. */
  def peek(n: Int = 0): Event

  final def skip(): Unit = next()
}

private[yaml] object EventSource {

  final class FromList(private[this] var events: List[Event]) extends EventSource {
    override def next(): Event =
      if (events.isEmpty) null
      else {
        val event = events.head
        events = events.tail
        event
      }

    override def peek(n: Int): Event = {
      var rest = events
      var i    = n
      while (i > 0 && rest.nonEmpty) {
        rest = rest.tail
        i -= 1
      }
      if (rest.isEmpty) null else rest.head
    }
  }

  /**
   * The events of a parser as it produces them, so that a document is composed without keeping
   * all of its events. An error of the parser is thrown, and kept in `failure`: it goes before
   * any error of the composer, which may come first when the two take turns.
   */
  final class FromParser(parser: ParserImpl) extends EventSource {
    // events parsed ahead for `peek`: `ahead(0)` is the next one
    private[this] var ahead      = new Array[Event](4)
    private[this] var aheadCount = 0

    /** The error of the parser, or null. */
    var failure: YamlError = null

    private def parse(): Event =
      try parser.nextEventOrNull()
      catch {
        case e: YamlError =>
          failure = e
          throw e
      }

    override def next(): Event =
      if (aheadCount == 0) parse()
      else {
        val event = ahead(0)
        aheadCount -= 1
        System.arraycopy(ahead, 1, ahead, 0, aheadCount)
        ahead(aheadCount) = null
        event
      }

    override def peek(n: Int): Event = {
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

    /** Parses the rest of the input, for its errors only. */
    def drain(): Unit =
      if (failure eq null) {
        try while (parser.nextEventOrNull() ne null) {}
        catch { case e: YamlError => failure = e }
      }
  }
}
