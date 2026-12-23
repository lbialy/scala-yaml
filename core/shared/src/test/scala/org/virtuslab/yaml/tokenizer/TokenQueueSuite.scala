package org.virtuslab.yaml.tokenizer

import scala.collection.mutable
import scala.util.Random

import org.virtuslab.yaml.Range
import org.virtuslab.yaml.internal.load.reader.StringReader
import org.virtuslab.yaml.internal.load.reader.TokenQueue
import org.virtuslab.yaml.internal.load.reader.token.TokenKind

class TokenQueueSuite extends munit.FunSuite {

  private val reader = new StringReader("")

  test("agrees with a buffer on random operations") {
    val random = new Random(42)
    (1 to 50).foreach { round =>
      val queue = new TokenQueue(reader)
      val model = mutable.ArrayBuffer.empty[(TokenKind, Range)]
      def checkHead(): Unit = if (model.nonEmpty) {
        assert(queue.head eq model.head._1)
        assert(queue.last eq model.last._1)
        assertEquals(queue.headRange, model.head._2)
      }
      // later rounds let the queue grow more before it shrinks
      (1 to 500).foreach { n =>
        val kind  = new TokenKind.Anchor(n.toString)
        val range = reader.rangeAt(n, 2 * n, 3 * n)
        random.nextInt(4 + round / 10) match {
          case 0 | 1 if model.nonEmpty =>
            queue.removeHead()
            model.remove(0)
          case 2 =>
            val at = random.nextInt(model.length + 1)
            queue.insert(at, kind, n, 2 * n, 3 * n)
            model.insert(at, (kind, range))
          case 3 =>
            queue.append(kind, n, 2 * n, 3 * n)
            model += ((kind, range))
          case _ =>
            queue.append(kind, range)
            model += ((kind, range))
        }
        assertEquals(queue.length, model.length)
        assertEquals(queue.isEmpty, model.isEmpty)
        assertEquals(queue.nonEmpty, model.nonEmpty)
        checkHead()
      }
      while (model.nonEmpty) {
        queue.removeHead()
        model.remove(0)
        checkHead()
      }
      assert(queue.isEmpty)
    }
  }
}
