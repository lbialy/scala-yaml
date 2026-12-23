package org.virtuslab.yaml.tokenizer

import scala.collection.mutable
import scala.util.Random

import org.virtuslab.yaml.Position
import org.virtuslab.yaml.Range
import org.virtuslab.yaml.internal.load.reader.TokenQueue
import org.virtuslab.yaml.internal.load.reader.token.Token
import org.virtuslab.yaml.internal.load.reader.token.TokenKind

class TokenQueueSuite extends munit.FunSuite {

  private def token(n: Int): Token =
    new Token(TokenKind.Comma, new Range(Position(n, 0, n), Vector.empty))

  test("agrees with a buffer on random operations") {
    val random = new Random(42)
    (1 to 50).foreach { round =>
      val queue = new TokenQueue
      val model = mutable.ArrayBuffer.empty[Token]
      // later rounds let the queue grow more before it shrinks
      (1 to 500).foreach { n =>
        random.nextInt(4 + round / 10) match {
          case 0 | 1 if model.nonEmpty => assert(queue.removeHead() eq model.remove(0))
          case 2 =>
            val at    = random.nextInt(model.length + 1)
            val added = token(n)
            queue.insert(at, added)
            model.insert(at, added)
          case 3 =>
            val added = List(token(n), token(n + 1000))
            queue.appendAll(added)
            model ++= added
          case _ =>
            val added = token(n)
            queue.append(added)
            model += added
        }
        assertEquals(queue.length, model.length)
        assertEquals(queue.isEmpty, model.isEmpty)
        assertEquals(queue.nonEmpty, model.nonEmpty)
        if (model.nonEmpty) {
          assert(queue.head eq model.head)
          assert(queue.last eq model.last)
        }
      }
      while (model.nonEmpty) assert(queue.removeHead() eq model.remove(0))
      assert(queue.isEmpty)
    }
  }
}
