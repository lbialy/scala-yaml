package org.virtuslab.yaml

import org.virtuslab.yaml.internal.load.reader.StringReader

/** `Range` splits its input lazily, and still behaves as the case class it used to be. */
class RangeSuite extends munit.FunSuite {

  private val lines    = Vector("a: b", "c")
  private val scanned  = new StringReader("a: b\nc").range
  private val explicit = Range(Position(0, 0, 0), lines)

  test("a scanned range has the lines of the input") {
    assertEquals(scanned.input, lines)
    assertEquals(scanned.end, None)
    assertEquals(scanned.errorMsg, "a: b\n^")
  }

  test("equality compares positions and lines") {
    assertEquals(scanned, explicit)
    assertEquals(scanned.hashCode, explicit.hashCode)
    assertEquals(new Range(Position(0, 0, 0), lines), explicit)
    assertNotEquals(scanned, explicit.copy(input = Vector("x")))
    assertNotEquals(scanned, explicit.copy(start = Position(1, 0, 1)))
    assertNotEquals(scanned, scanned.withEndPos(Position(1, 0, 1)))
  }

  test("extractor, copy, product and toString") {
    val end                        = Position(1, 0, 1)
    val Range(start, input, noEnd) = scanned
    assertEquals((start, input, noEnd), (Position(0, 0, 0), lines, None))
    assertEquals(scanned.copy(end = Some(end)), scanned.withEndPos(end))
    assertEquals(scanned.productIterator.toList, List[Any](start, lines, None))
    assertEquals(scanned.productElementNames.toList, List("start", "input", "end"))
    assertEquals(explicit.toString, s"Range(${Position(0, 0, 0)},$lines,None)")
  }
}
