package org.virtuslab.yaml
package tokenizer

import org.virtuslab.yaml.internal.load.reader.token.ScalarStyle
import org.virtuslab.yaml.internal.load.reader.token.TokenKind._

/** The simple key table: implicit keys, their 1024 character limit, and token order. */
class SimpleKeySuite extends BaseYamlSuite {

  private def plain(s: String)  = Scalar(s, ScalarStyle.Plain)
  private def quoted(s: String) = Scalar(s, ScalarStyle.DoubleQuoted)

  private def isError(yaml: String): Boolean = parseYaml(yaml).isLeft

  private def keyOfLength(n: Int): String = "k" * n

  // bug 27
  test("implicit key of 1024 characters is accepted, longer is an error") {
    assert(parseYaml(keyOfLength(1024) + ": v").isRight)
    assert(isError(keyOfLength(1025) + ": v"))
    assert(isError(keyOfLength(1100) + ": v"))
  }

  test("the 1024 character limit counts white space before the colon") {
    assert(parseYaml(keyOfLength(1020) + "    : v").isRight)
    assert(isError(keyOfLength(1020) + "     : v"))
  }

  test("the limit applies to quoted keys and to keys inside a block sequence") {
    assert(parseYaml("\"" + keyOfLength(1000) + "\": v").isRight)
    assert(isError("\"" + keyOfLength(1100) + "\": v"))
    assert(parseYaml("- " + keyOfLength(1024) + ": v").isRight)
    assert(isError("- " + keyOfLength(1025) + ": v"))
  }

  test("a long scalar that is not a key is fine") {
    assert(parseYaml("k: " + keyOfLength(5000)).isRight)
    assert(parseYaml(keyOfLength(5000)).isRight)
    assert(parseYaml("- " + keyOfLength(5000)).isRight)
  }

  test("a key may span lines inside a flow mapping") {
    assert(parseYaml("{ \"foo\"\n  : bar }").isRight)
    assert(parseYaml("{ foo\n  : bar }").isRight)
  }

  test("a multi-line plain scalar is not an implicit key") {
    assert(isError("a\n b: c\n"))
    assert(isError("k: a\n  b: c\n"))
  }

  test("a token at the indentation of a block mapping must be a key") {
    assert(isError("a: 1\nb\n"))
    assert(isError("a: 1\nb\nc: 2\n"))
    assert(isError("a: 1\n*b\n"))
    assert(isError("a: 1\n\"b\"\nc: 2\n"))
    assert(parseYaml("a: 1\nb: 2\n").isRight)
  }

  test("key, anchor, tag and alias order") {
    assertTokenEquals(
      "&a !!str key: v".tokens,
      List(
        MappingStart,
        MappingKey,
        Anchor("a"),
        Tag(
          org.virtuslab.yaml.internal.load.TagValue.Shorthand(
            org.virtuslab.yaml.internal.load.TagHandle.Secondary,
            "str"
          )
        ),
        plain("key"),
        MappingValue,
        plain("v"),
        BlockEnd
      )
    )
    assertTokenEquals(
      "*a : v".tokens,
      List(MappingStart, MappingKey, Alias("a"), MappingValue, plain("v"), BlockEnd)
    )
  }

  test("only the first token of a key starts the candidate") {
    assertTokenEquals(
      "&a b: c\n&d e: f\n".tokens,
      List(
        MappingStart,
        MappingKey,
        Anchor("a"),
        plain("b"),
        MappingValue,
        plain("c"),
        MappingKey,
        Anchor("d"),
        plain("e"),
        MappingValue,
        plain("f"),
        BlockEnd
      )
    )
  }

  test("nested block mappings and sequences keep their key tokens in place") {
    assertTokenEquals(
      "a:\n  b: 1\n  c:\n  - x\n".tokens,
      List(
        MappingStart,
        MappingKey,
        plain("a"),
        MappingValue,
        MappingStart,
        MappingKey,
        plain("b"),
        MappingValue,
        plain("1"),
        MappingKey,
        plain("c"),
        MappingValue,
        SequenceValue,
        plain("x"),
        BlockEnd,
        BlockEnd
      )
    )
  }

  test("flow mapping and flow sequence keys") {
    assertTokenEquals(
      "{a: 1, \"b\": 2}".tokens,
      List(
        FlowMappingStart,
        MappingKey,
        plain("a"),
        MappingValue,
        plain("1"),
        Comma,
        MappingKey,
        quoted("b"),
        MappingValue,
        plain("2"),
        FlowMappingEnd
      )
    )
    assertTokenEquals(
      "[a, b: c]".tokens,
      List(
        FlowSequenceStart,
        plain("a"),
        Comma,
        MappingKey,
        plain("b"),
        MappingValue,
        plain("c"),
        FlowSequenceEnd
      )
    )
  }

  test("a candidate does not leak over a comma or a closing bracket") {
    // `a` and `b` are plain entries, the colon after `]` makes the whole sequence the key
    assertTokenEquals(
      "[a, b]: c".tokens,
      List(
        MappingStart,
        MappingKey,
        FlowSequenceStart,
        plain("a"),
        Comma,
        plain("b"),
        FlowSequenceEnd,
        MappingValue,
        plain("c"),
        BlockEnd
      )
    )
    assertTokenEquals(
      "[a, [b]]".tokens,
      List(
        FlowSequenceStart,
        plain("a"),
        Comma,
        FlowSequenceStart,
        plain("b"),
        FlowSequenceEnd,
        FlowSequenceEnd
      )
    )
  }

  test("a value after a key on the same line is not a key") {
    assert(isError("a: b: c"))
    assert(isError("- a: - b"))
  }

  test("`- ` allows a key on the same line") {
    assertTokenEquals(
      "- a: b\n".tokens,
      List(
        SequenceStart,
        SequenceValue,
        MappingStart,
        MappingKey,
        plain("a"),
        MappingValue,
        plain("b"),
        BlockEnd,
        BlockEnd
      )
    )
  }

  test("keys across documents") {
    val events = parseManyYamls("a: 1\n---\nb: 2\n")
    assert(events.isRight)
    assertEquals(events.toOption.get.size, 2)
    assert(isError("a\n---\nb: 2\nc\n"))
  }
}
