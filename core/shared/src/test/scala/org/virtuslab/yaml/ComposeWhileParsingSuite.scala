package org.virtuslab.yaml

/**
 * `parseYaml` composes the first document while the input is still being parsed: which error wins
 * and what happens to further documents must not depend on that.
 */
class ComposeWhileParsingSuite extends munit.FunSuite {

  private val duplicate = "a: 1\na: 2\n"
  private val broken    = "b: ]\n"
  private val keepFirst =
    ParseSettings.default.withMultipleDocuments(MultipleDocuments.KeepFirst)
  private val keepLast =
    ParseSettings.default.withMultipleDocuments(MultipleDocuments.KeepLast)

  private def message(r: Either[YamlError, Node]): String = r.fold(_.msg, n => s"parsed $n")

  test("an error of the composer is reported when the input is well-formed") {
    assert(message(parseYaml(duplicate)).startsWith("Duplicate key"))
  }

  test("an error of the parser goes before an earlier one of the composer") {
    assert(parseYaml(duplicate + broken).left.exists(!_.isInstanceOf[ComposerError]))
    assert(parseYaml(duplicate + "---\n" + broken).left.exists(!_.isInstanceOf[ComposerError]))
  }

  test("several documents are an error, whatever the first one holds") {
    assert(message(parseYaml(s"a\n---\nb\n")).contains("more than one YAML document"))
    assert(message(parseYaml(s"$duplicate---\nb\n")).contains("more than one YAML document"))
  }

  test("KeepFirst ignores what later documents hold, but not that they are malformed") {
    assertEquals(parseYaml(s"a\n---\n$duplicate")(keepFirst), Right(Node.ScalarNode("a")))
    assert(parseYaml(s"a\n---\n$broken")(keepFirst).isLeft)
  }

  test("KeepLast composes every document") {
    assertEquals(parseYaml(s"a\n---\nb\n")(keepLast), Right(Node.ScalarNode("b")))
    assert(message(parseYaml(s"$duplicate---\nb\n")(keepLast)).startsWith("Duplicate key"))
  }

  test("comments that need events further ahead") {
    val settings = ParseSettings.default.withComments(true)
    val input    = "# one\n---\na: 1 # two\n# three\n\n# four\n...\n# five\n"
    val one      = parseYaml(input)(settings)
    val many     = parseManyYamls(input)(settings).map(_.head)
    assert(one.isRight)
    assert(one.exists(n => many.exists(n.sameAs(_))))
  }
}
