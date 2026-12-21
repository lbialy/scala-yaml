package org.virtuslab.yaml
package tokenizer

import org.virtuslab.yaml.internal.load.reader.Chars
import org.virtuslab.yaml.internal.load.reader.Reader
import org.virtuslab.yaml.internal.load.reader.StringReader

class CharactersAndReaderSpec extends BaseYamlSuite {

  /** Nodes compare positions too: reduce a node to plain Scala values first. */
  private def simple(node: Node): Any = node match {
    case Node.ScalarNode(v, _)    => v
    case Node.SequenceNode(ns, _) => ns.map(simple).toList
    case Node.MappingNode(ms, _)  => ms.toList.map { case (k, v) => simple(k) -> simple(v) }
  }

  private def parsed(yaml: String): Either[YamlError, Any] = parseYaml(yaml).map(simple)

  private def isError(yaml: String): Boolean = parseYaml(yaml).isLeft

  private def entries(pairs: (String, String)*): Right[YamlError, Any] = Right(pairs.toList)

  // bug 4
  test("tab as indentation of a block mapping is an error") {
    assert(isError("a:\n\tb: 1"))
    assert(isError("a:\n  b:\n\tc: 1"))
    assert(isError("---\na:\n\tb:\n\t\tc: value\n"))
  }

  test("tabs that are not indentation are fine") {
    assertEquals(parsed("a:\t1\n"), entries("a" -> "1"))
    assertEquals(parsed("a: 1\n\t\nb: 2\n"), entries("a" -> "1", "b" -> "2"))
    assertEquals(parsed("a: 1\n\t# comment\nb: 2\n"), entries("a" -> "1", "b" -> "2"))
    assertEquals(parsed("- a\n-\tb\n"), Right(List("a", "b")))
  }

  test("tab before a nested block sequence entry is an error") {
    assert(isError("-\t-"))
    assert(isError("- \t-"))
  }

  test("tab as indentation of a continuation line is an error") {
    assert(isError("foo: \"bar\n\tbaz\""))
    assert(isError("- [\n\tfoo,\n foo\n ]"))
    assertEquals(parsed("\"bar\n\tbaz\""), Right("bar baz"))
  }

  test("tab in the indentation of a block scalar's leading line is an error") {
    assert(isError("foo: |\n\t\nbar: 1\n"))
  }

  // bug 11
  test("ideographic space is not YAML whitespace") {
    assertEquals(parsed("a:\u3000b"), Right("a:\u3000b"))
    assertEquals(parsed("a\u3000: b"), entries("a\u3000" -> "b"))
    assertEquals(parsed("&a\u3000b c"), Right("c"))
  }

  test("other Unicode spaces do not separate tokens") {
    assertEquals(parsed("a:\u00a0b"), Right("a:\u00a0b"))
    assertEquals(parsed("a:\u2003b"), Right("a:\u2003b"))
  }

  // bug 17
  test("NUL is not printable and does not end the document") {
    assert(isError("a: b\u0000c: d"))
    assert(isError("a: b\u0000"))
    assert(isError("\u0000"))
    assert(isError("a: \"b\u0000\""))
    assert(isError("# c\u0000\na: b"))
  }

  test("other non-printable characters are errors") {
    assert(isError("a: b\u0001"))
    assert(isError("a: \u007f"))
    assert(isError("a: \ufffe"))
    assert(parseYaml("a: \u0085x").isRight)
    assertEquals(parsed("a: \ud83d\ude00"), entries("a" -> "\ud83d\ude00"))
  }

  // bug 21
  test("a tab separates a comment from a plain scalar") {
    assertEquals(parsed("a: b\t# c"), entries("a" -> "b"))
    assertEquals(parsed("a: b \t # c\n"), entries("a" -> "b"))
  }

  // bug 19
  test("a comment needs whitespace before the hash") {
    assert(isError("a: 'b'#c"))
    assert(isError("key: \"value\"# invalid comment"))
    assert(isError("block: ># comment\n  scalar\n"))
    assert(isError("[a,#c\n b]"))
    assertEquals(parsed("a: 'b' #c"), entries("a" -> "b"))
    assertEquals(parsed("a: x#y"), entries("a" -> "x#y"))
  }

  // bug 23
  test("lone CR is a line break") {
    assertEquals(parsed("a: 1\rb: 2\r"), entries("a" -> "1", "b" -> "2"))
    assertEquals(parsed("a: 1\r\nb: 2\r\n"), entries("a" -> "1", "b" -> "2"))
    assertEquals(parsed("a: 1\nb: 2\n"), entries("a" -> "1", "b" -> "2"))
    assertEquals(parsed("a:\r  b: 1\r"), Right(List("a" -> List("b" -> "1"))))
  }

  test("a lone CR does not swallow the following character") {
    val reader = new StringReader("a\rb\r\nc\n\rd")
    assertEquals(reader.read(), 'a')
    assertEquals(reader.read(), '\n') // lone CR
    assertEquals((reader.line, reader.column), (1, 0))
    assertEquals(reader.read(), 'b')
    assertEquals(reader.read(), '\n') // CRLF is one break
    assertEquals((reader.line, reader.column), (2, 0))
    assertEquals(reader.read(), 'c')
    assertEquals(reader.read(), '\n') // LF followed by CR: two breaks
    assertEquals((reader.line, reader.column), (3, 0))
    assertEquals(reader.read(), '\n')
    assertEquals((reader.line, reader.column), (4, 0))
    assertEquals(reader.read(), 'd')
    assertEquals(reader.peek(), Reader.EOF)
  }

  test("skipWhitespaces skips s-white and every kind of line break") {
    val reader = new StringReader(" \t\r\r\n\n x")
    reader.skipWhitespaces()
    assertEquals(reader.peek(), 'x'.toInt)
    assertEquals(reader.line, 3)
    assertEquals(reader.column, 1)
    val reader2 = new StringReader("\u3000x")
    reader2.skipWhitespaces()
    assertEquals(reader2.peek(), '\u3000'.toInt)
  }

  test("errors after a lone CR report the right line") {
    val Left(err) = parseYaml("a: 1\rb: [\r c: 2\r ]]"): @unchecked
    assert(err.msg.contains("\n ]]\n"), err.msg)
    assertEquals(StringReader.splitLines("a\rb\r\nc\nd"), Vector("a", "b\r", "c", "d"))
  }

  test("EOF is not a character") {
    val reader = new StringReader("a\u0000")
    assertEquals(reader.peek(0), 'a'.toInt)
    assertEquals(reader.peek(1), 0)
    assertEquals(reader.peek(2), Reader.EOF)
    assertEquals(reader.peekBack(1), Reader.EOF)
    assert(!reader.isEnd)
    reader.skipCharacter()
    assert(scala.util.Try(reader.skipCharacter()).isFailure) // NUL is not printable
  }

  test("breakLength") {
    val reader = new StringReader("\r\n\r\n\n")
    assertEquals(reader.breakLength(0), 2)
    assertEquals(reader.breakLength(2), 2)
    assertEquals(reader.breakLength(4), 1)
    assertEquals(reader.breakLength(5), 0)
    assert(reader.isNextNewline)
    assert(!new StringReader("a\n").isNextNewline)
  }

  test("character classes") {
    assert(Chars.isWhite(' ') && Chars.isWhite('\t'))
    assert(!Chars.isWhite('\n') && !Chars.isWhite('\u3000') && !Chars.isWhite('\u000b'))
    assert(Chars.isBreak('\n') && Chars.isBreak('\r') && !Chars.isBreak('\u0085'))
    assert(Chars.isBlankOrEnd(Chars.EOF) && Chars.isBlankOrEnd('\t') && !Chars.isBlankOrEnd('a'))
    assert(Chars.isNsChar('a') && Chars.isNsChar('\u3000') && !Chars.isNsChar(' '))
    assert(!Chars.isNsChar(Chars.EOF) && !Chars.isNsChar('\n'))
    assert(Chars.isFlowIndicator('[') && Chars.isFlowIndicator(',') && !Chars.isFlowIndicator(':'))
    assert(Chars.isIndicator('-') && Chars.isIndicator('@') && !Chars.isIndicator('a'))
    assert(Chars.isNsAnchorChar('a') && !Chars.isNsAnchorChar(']'))
    assert(Chars.isNsPlainSafe(',', inFlow = false) && !Chars.isNsPlainSafe(',', inFlow = true))
    assert(!Chars.isPrintable(0) && !Chars.isPrintable(0x7f) && !Chars.isPrintable(0xfffe))
    assert(Chars.isPrintable('\t') && Chars.isPrintable(0x85) && Chars.isPrintable('\u3000'))
  }

  test("block scalar header and leading lines") {
    assert(isError("a: >\n \n  \n   \n invalid\n"))
    assert(isError("---\nblock scalar: |\n     \n  more spaces at the beginning\n  are invalid\n"))
    assert(isError("a: |0\n x\n"))
    assert(isError("a: | x\n  y\n"))
    assertEquals(parsed("a: |\n  x\n"), entries("a" -> "x\n"))
  }

  test("unterminated quoted scalars are errors") {
    assert(isError("\"abc"))
    assert(isError("a: 'abc"))
  }

  test("`:` and `-` at the very end of the input are indicators") {
    assertEquals(parsed("a:"), entries("a" -> ""))
    assertEquals(parsed("-"), Right(List("")))
  }
}
