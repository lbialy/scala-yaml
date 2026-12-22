package org.virtuslab.yaml
package parser

import org.virtuslab.yaml.internal.load.parse.EventKind._

/** `%YAML`, reserved directives and where a directive may appear (#8, bugs 3 and 28). */
class DirectiveSuite extends BaseYamlSuite {

  private def rejected(yaml: String)(implicit loc: munit.Location): Unit =
    assert(parseManyYamls(yaml).isLeft, s"accepted: ${yaml.replace("\n", "\\n")}")

  private def accepted(yaml: String)(implicit loc: munit.Location): Unit =
    assert(
      parseManyYamls(yaml).isRight,
      s"rejected: ${yaml.replace("\n", "\\n")}: ${parseManyYamls(yaml)}"
    )

  private def scalar(yaml: String): Either[YamlError, Any] =
    parseYaml(yaml).map { case Node.ScalarNode(v, _) => v; case other => other }

  test("bug 3: %YAML 1.2 and 1.1 are accepted") {
    assertEquals(scalar("%YAML 1.2\n--- text\n"), Right("text"))
    assertEquals(scalar("%YAML 1.1\n---\ntext\n"), Right("text"))
    assertEquals(scalar("%YAML  1.1  # comment\n---\ntext\n"), Right("text"))
    assertEquals(scalar("%YAML \t 1.1\n---\ntext\n"), Right("text"))
  }

  test("bug 3: a higher minor version is accepted, another major version is not") {
    assertEquals(
      scalar("%YAML 1.3 # Attempt parsing\n          # with a warning\n---\n\"foo\"\n"),
      Right("foo")
    )
    rejected("%YAML 2.0\n---\nfoo\n")
    rejected("%YAML 0.9\n---\nfoo\n")
  }

  private def message(text: String): String =
    parseYaml(text).fold(_.msg, n => fail(s"accepted: $n"))

  test("%YAML versions: any 1.x is read as 1.2, without a warning") {
    val body     = "---\na: yes\nb: 010\nc: 0o10\nd: 1:30\n"
    val expected = parseYaml(body)
    assert(expected.isRight)
    List("1.0", "1.1", "1.2", "1.3", "1.10", "1.99", "1.99999999999999999999").foreach { v =>
      assertEquals(parseYaml(s"%YAML $v\n$body"), expected, v)
    }
  }

  test("%YAML versions: another major version is an error that names it") {
    List("2.0", "0.9", "3.1", "11.2").foreach { v =>
      val msg = message(s"%YAML $v\n---\nfoo\n")
      assert(msg.contains(s"Unsupported YAML version $v"), msg)
    }
  }

  test("%YAML versions: a malformed version is an error that says what is expected") {
    List("", " ", " 1", " 1.", " .2", " a.b", " v1.2", " -1.2", " \"1.2\"", " # 1.2").foreach { v =>
      val msg = message(s"%YAML$v\n---\nfoo\n")
      assert(msg.contains("%YAML needs a version like 1.2"), s"[$v] $msg")
    }
    List("1.2.3", "1.2a", "1.2 1.2", "1.2#c").foreach { v =>
      val msg = message(s"%YAML $v\n---\nfoo\n")
      assert(msg.contains("after the %YAML version"), s"[$v] $msg")
    }
  }

  test("%YAML versions: one directive for each document") {
    List("%YAML 1.2\n%YAML 1.2\n", "%YAML 1.1\n%YAML 1.2\n", "%YAML 1.2\n%TAG !e! !x\n%YAML 1.2\n")
      .foreach { d =>
        val msg = message(s"$d---\nfoo\n")
        assert(msg.contains("A single %YAML directive"), msg)
      }
    // each document can have its own
    val docs = parseManyYamls("%YAML 1.1\n---\na\n...\n%YAML 1.2\n---\nb\n")
    assertEquals(docs.map(_.size), Right(2))
  }

  test("a malformed %YAML directive is an error") {
    rejected("%YAML\n---\nfoo\n")
    rejected("%YAML 1\n---\nfoo\n")
    rejected("%YAML 1.\n---\nfoo\n")
    rejected("%YAML a.b\n---\nfoo\n")
    rejected("%YAML 1.1#...\n---\n")
    rejected("%YAML 1.2 foo\n---\nfoo\n")
    rejected("%YAML 1.2\n%YAML 1.2\n---\nfoo\n")
  }

  test("bug 28: reserved directives are ignored") {
    assertEquals(
      scalar("%FOO  bar baz # Should be ignored\n              # with a warning.\n---\n\"foo\"\n"),
      Right("foo")
    )
    assertEquals(scalar("%FOO bar\n--- \"foo\"\n"), Right("foo"))
    // names are whole words: these are reserved directives, not %YAML
    assertEquals(scalar("%YAM 1.1\n---\nx\n"), Right("x"))
    assertEquals(scalar("%YAMLL 1.1\n---\nx\n"), Right("x"))
    assertEquals(scalar("%FOO\n---\nx\n"), Right("x"))
  }

  test("a directive is followed by `---`") {
    rejected("%YAML 1.2\nfoo\n")
    rejected("%FOO bar\nfoo\n")
    rejected("%YAML 1.2\n")
    rejected("%TAG !e! tag:example.com,2000:\n")
  }

  test("a directive needs a name and is a line of its own") {
    rejected("%\n---\nfoo\n")
    rejected("%  foo\n---\nfoo\n")
    rejected("--- \n%YAML 1.2\n")
    rejected("a: %YAML 1.2\n")
    rejected("- %FOO\n")
  }

  test("`%` inside a scalar is content") {
    assertEquals(scalar("matches %\n"), Right("matches %"))
    assertEquals(scalar("---\n|\n%YAML 1.2\n"), Right("%YAML 1.2\n"))
    assertEquals(scalar("a\n %b\n"), Right("a %b"))
    assert(parseYaml("matches %: 20\n").isRight)
  }

  test("directives need `...` after a document, and apply to the next document only") {
    rejected("---\nscalar1 # comment\n%YAML 1.2\n---\nscalar2\n")
    rejected("%YAML 1.2\n---\n%YAML 1.2\n---\n3\n")
    val events = "Document\n---\n# Empty\n...\n%YAML 1.2\n---\nmatches %: 20\n".events
    assert(events.isRight, events.toString)
    val e = events.toOption.get
    assertEquals(e.count(_.isInstanceOf[DocumentStart]), 3)
    assertEquals(e.last, StreamEnd)
    accepted("%YAML 1.2\n---\nDocument\n... # Suffix\n")
    accepted("%YAML 1.2\n--- |\n%!PS-Adobe-2.0\n...\n%YAML 1.2\n---\n# Empty\n...\n")
  }

  test("%TAG still works and is cleared between documents") {
    assertEquals(
      scalar("%TAG !e! tag:example.com,2000:\n---\n!e!foo bar\n"),
      Right("bar")
    )
    rejected("%TAG !e! tag:example.com,2000:\n---\n!e!foo a\n...\n---\n!e!foo b\n")
  }
}
