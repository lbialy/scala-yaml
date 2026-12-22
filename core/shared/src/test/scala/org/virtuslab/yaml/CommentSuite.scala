package org.virtuslab.yaml

import org.virtuslab.yaml.Node.{MappingNode, ScalarNode, SequenceNode}
import org.virtuslab.yaml.internal.load.parse.{EventKind, ParserImpl}
import org.virtuslab.yaml.internal.load.reader.Tokenizer

/**
 * Comments and blank lines (#16): one test per attachment rule of PARSER.md ("Comments"), with
 * the example of the rule. `parse` keeps comments; `plain` is the default (off).
 */
class CommentSuite extends munit.FunSuite {

  private val on = ParseSettings.default.withComments(true)

  private def parse(yaml: String): Node = parseYaml(yaml)(on) match {
    case Right(n)  => n
    case Left(err) => fail(s"parse failed: ${err.msg}\n$yaml")
  }
  private def parseMany(yaml: String): List[Node] = parseManyYamls(yaml)(on) match {
    case Right(n)  => n
    case Left(err) => fail(s"parse failed: ${err.msg}\n$yaml")
  }

  private def comments(n: Node): Comments = n.presentation.comments
  private def show(cs: List[Comment]): List[String] =
    cs.map(c => if (c.isBlankLine) "<blank>" else "#" + c.text)
  private def block(n: Node): List[String] = show(comments(n).block)
  private def end(n: Node): List[String]   = show(comments(n).end)
  private def inl(n: Node): Option[String] = comments(n).inline.map(_.text)

  private def entries(n: Node): List[(Node, Node)] = n match {
    case m: MappingNode => m.mappings.toList
    case other          => fail(s"not a mapping: $other")
  }
  private def key(n: Node, i: Int): Node   = entries(n)(i)._1
  private def value(n: Node, i: Int): Node = entries(n)(i)._2
  private def items(n: Node): List[Node] = n match {
    case s: SequenceNode => s.nodes.toList
    case other           => fail(s"not a sequence: $other")
  }

  // ---------- rule 1: block comments and blank lines go to the following node ----------

  test("rule 1: block comments before a mapping entry go to its key") {
    val n = parse("# about a\na: 1\n# about b\n# more about b\nb: 2\n")
    assertEquals(block(key(n, 0)), List("# about a"))
    assertEquals(block(key(n, 1)), List("# about b", "# more about b"))
    assert(comments(value(n, 0)).isEmpty)
    assert(comments(n).block.isEmpty, "not on the mapping itself")
  }

  test(
    "rule 1: before the first entry of a block collection they go to the first key or element, not to the collection"
  ) {
    val m = parse("# first\nk: v\n")
    assert(comments(m).isEmpty)
    assertEquals(block(key(m, 0)), List("# first"))
    val s = parse("# first\n- a\n- b\n")
    assert(comments(s).isEmpty)
    assertEquals(block(items(s).head), List("# first"))
    val nested = parse("outer:\n  # about inner\n  inner: 1\n")
    assertEquals(block(key(value(nested, 0), 0)), List("# about inner"))
    val seqInMap = parse("k:\n  # about the element\n  - a\n")
    assertEquals(block(items(value(seqInMap, 0)).head), List("# about the element"))
  }

  test("rule 1: a block comment before a sequence element goes to the element") {
    val n = parse("- a\n# about b\n- b\n")
    assertEquals(block(items(n)(1)), List("# about b"))
    assert(comments(items(n).head).isEmpty)
  }

  test("rule 1: a flow collection on its own line takes the block comments itself") {
    val n = parse("k:\n  # about the list\n  [a, b]\n")
    assertEquals(block(value(n, 0)), List("# about the list"))
    val top = parse("# top\n[a]\n")
    assertEquals(block(top), List("# top"))
  }

  test("rule 1: the text is kept exactly and the column is the column of the #") {
    val n = parse("#  spaced  out  \n  #\n#!shebang\na: 1\n")
    // (the comment at column 2 and the one with no text are in the block list too)
    assertEquals(show(comments(key(n, 0)).block), List("#  spaced  out  ", "#", "#!shebang"))
    assertEquals(comments(key(n, 0)).block.map(_.column), List(0, 2, 0))
    assertEquals(comments(key(n, 0)).block.map(_.kind).distinct, List(CommentKind.Block))
  }

  // ---------- rule 2: inline comments ----------

  test("rule 2: an inline comment goes to the value that ends on its line") {
    val n = parse("a: 1 # one\nb: two   # two\n")
    assertEquals(inl(value(n, 0)), Some(" one"))
    assertEquals(inl(value(n, 1)), Some(" two"))
    assert(comments(key(n, 0)).isEmpty)
    assertEquals(comments(value(n, 1)).inline.map(_.kind), Some(CommentKind.Inline))
  }

  test("rule 2: the column of an inline comment keeps its spacing") {
    val n = parse("a: 1 # near\nbbb: 2      # far\n")
    // `1` ends at column 4, `#` is at column 5; `2` ends at column 6 and `#` is at column 12
    assertEquals(comments(value(n, 0)).inline.map(_.column), Some(5))
    assertEquals(comments(value(n, 1)).inline.map(_.column), Some(12))
  }

  test("rule 2: when the value starts on the next line the comment goes to the key") {
    val n = parse("a: # about a\n  b: 1\nc: # about c\n  - x\n")
    assertEquals(inl(key(n, 0)), Some(" about a"))
    assertEquals(inl(key(n, 1)), Some(" about c"))
    assert(comments(key(value(n, 0), 0)).isEmpty)
  }

  test(
    "rule 2: an inline comment after a sequence element, a quoted scalar and a block scalar header"
  ) {
    val n = parse("- a # one\n- \"b\" # two\n- 'c' # three\n")
    assertEquals(items(n).map(inl), List(Some(" one"), Some(" two"), Some(" three")))
    val b = parse("a: |  # header\n  text\nb: >-  # other\n  more\n")
    assertEquals(inl(value(b, 0)), Some(" header"))
    assertEquals(inl(value(b, 1)), Some(" other"))
  }

  test(
    "rule 2: an inline comment after a flow collection goes to the collection, after an element to the element"
  ) {
    val n = parse("a: [x, y] # list\nb: {k: v} # map\nc: [p, # first\n  q] # all\n")
    assertEquals(inl(value(n, 0)), Some(" list"))
    assert(comments(items(value(n, 0)).last).isEmpty)
    assertEquals(inl(value(n, 1)), Some(" map"))
    assertEquals(inl(items(value(n, 2)).head), Some(" first"))
    assertEquals(inl(value(n, 2)), Some(" all"))
  }

  test("rule 2: the last entry of a block collection takes the inline comment of its line") {
    val n = parse("a:\n  b: 1 # deep\nc: 2\n")
    assertEquals(inl(value(value(n, 0), 0)), Some(" deep"))
    assert(comments(value(n, 0)).inline.isEmpty)
  }

  test("rule 2: an inline comment with no node on its line is a block comment of the next node") {
    val seq = parse("- # after the dash\n  a\n- b\n")
    assertEquals(block(items(seq).head), List("# after the dash"))
    val marker = parse("--- # after the marker\na: 1\n")
    assertEquals(block(key(marker, 0)), List("# after the marker"))
    val directive = parse("%YAML 1.2 # version\n---\na: 1\n")
    assertEquals(block(key(directive, 0)), List("# version"))
    val anchor = parse("a: &x # after the anchor\n  b\n")
    assertEquals(inl(key(anchor, 0)), Some(" after the anchor"))
  }

  test("rule 2: an empty value does not take the comments that belong to the next entry") {
    val n = parse("a: # about a\n# about b\nb: 1\n")
    assertEquals(inl(key(n, 0)), Some(" about a"))
    assertEquals(block(key(n, 1)), List("# about b"))
    assert(comments(value(n, 0)).isEmpty)
  }

  // ---------- rule 3: end comments ----------

  test("rule 3: after the last entry of a block collection, indented like its entries or more") {
    val n = parse("a:\n  b:\n    c: 1\n    # end of b\n  # end of a\nd: 2\n  # end of the root\n")
    val a = value(n, 0)
    val b = value(a, 0)
    assertEquals(end(b), List("# end of b"))
    assertEquals(end(a), List("# end of a"))
    assertEquals(end(n), List("# end of the root"))
    assertEquals(comments(b).end.map(_.kind), List(CommentKind.End))
  }

  test("rule 3: a comment dedented to the parent goes to the next node as a block comment") {
    val n = parse("a:\n  b: 1\n# about c\nc: 2\n")
    assert(end(value(n, 0)).isEmpty)
    assertEquals(block(key(n, 1)), List("# about c"))
  }

  test(
    "rule 3: a sequence written at its key's column owns only comments indented more than the dashes"
  ) {
    val n = parse("key:\n- a\n- b\n# about next\nnext: 1\n")
    assert(end(value(n, 0)).isEmpty)
    assertEquals(block(key(n, 1)), List("# about next"))
    val deeper = parse("key:\n- a\n  # about a's end\nnext: 1\n")
    assertEquals(end(value(deeper, 0)), List("# about a's end"))
  }

  test("rule 3: a sequence in a sequence and a root sequence take their end comments") {
    val n     = parse("- - a\n    # end of the inner\n # end of the outer element\n# end\n")
    val inner = items(items(n).head)
    assertEquals(end(items(n).head), List("# end of the inner"))
    assertEquals(end(n), List("# end of the outer element", "# end"))
    assert(inner.nonEmpty)
  }

  test("rule 3: a flow collection takes everything before its closing bracket") {
    val n = parse("a: [x,\n  # before the bracket\n\n  # and another\n  ]\n")
    assertEquals(end(value(n, 0)), List("# before the bracket", "<blank>", "# and another"))
    val m = parse("{a: 1,\n  # last\n  }\n")
    assertEquals(end(m), List("# last"))
  }

  test("rule 3: the root of a document takes the comments after it, whatever the root is") {
    val scalar = parse("text # inline\n# end 1\n# end 2\n")
    assertEquals(inl(scalar), Some(" inline"))
    assertEquals(end(scalar), List("# end 1", "# end 2"))
    val seq = parse("- a\n# end\n")
    assertEquals(end(seq), List("# end"))
  }

  // ---------- rule 4: blank lines ----------

  test("rule 4: blank lines are kept in order with the comments around them") {
    val n = parse("a: 1\n\n# about b\n\n\nb: 2\n")
    assertEquals(block(key(n, 1)), List("<blank>", "# about b", "<blank>", "<blank>"))
    assertEquals(comments(key(n, 1)).block.map(_.kind).head, CommentKind.BlankLine)
  }

  test(
    "rule 4: blank lines with spaces on them count; a line break inside a quoted scalar does not"
  ) {
    val n = parse("a: 1\n   \nb: \"x\n\n  y\"\nc: 3\n")
    assertEquals(block(key(n, 1)), List("<blank>"))
    assert(comments(key(n, 2)).isEmpty, "the empty line in the scalar is content")
  }

  test("rule 4: blank lines at the start and at the end of a document are kept") {
    val n = parse("\n\n# first\n\na: 1\n\n\n")
    assertEquals(block(key(n, 0)), List("<blank>", "<blank>", "# first", "<blank>"))
    assertEquals(end(n), List("<blank>", "<blank>"))
    assertEquals(block(key(parse("\na: 1\n"), 0)), List("<blank>"))
    val docs = parseMany("a: 1\n\n---\n\nb: 2\n")
    assertEquals(end(docs(0)), List("<blank>"))
    assertEquals(block(key(docs(1), 0)), List("<blank>"))
  }

  test("rule 4: a blank line between the last entry and an end comment is kept in front of it") {
    val n = parse("a: 1\n\n# end\n\n")
    assertEquals(end(n), List("<blank>", "# end", "<blank>"))
  }

  test(
    "rule 4: blank lines after a block scalar are blank lines of the next node, unless the scalar keeps them"
  ) {
    val clip = parse("a: |\n  one\n\n  two\n\n\nb: 1\n")
    assertEquals(value(clip, 0).asInstanceOf[ScalarNode].value, "one\n\ntwo\n")
    assertEquals(block(key(clip, 1)), List("<blank>", "<blank>"))
    val strip = parse("a: >-\n  one\n\nb: 1\n")
    assertEquals(block(key(strip, 1)), List("<blank>"))
    val keep = parse("a: |+\n  one\n\nb: 1\n")
    assertEquals(value(keep, 0).asInstanceOf[ScalarNode].value, "one\n\n")
    assert(comments(key(keep, 1)).isEmpty, "the empty line is the scalar's content")
  }

  test("rule 4: blank lines after a multi-line plain scalar are blank lines of the next node") {
    val n = parse("a: one\n  two\n\n# about b\nb: 1\n")
    assertEquals(value(n, 0).asInstanceOf[ScalarNode].value, "one two")
    assertEquals(block(key(n, 1)), List("<blank>", "# about b"))
    val inside = parse("a: one\n\n  two\nb: 1\n")
    assertEquals(value(inside, 0).asInstanceOf[ScalarNode].value, "one\ntwo")
    assert(comments(key(inside, 1)).isEmpty)
  }

  test("rule 4: blank lines inside a block scalar are content, not blank lines of the node") {
    val n = parse("a: |\n  one\n\n  two\nb: 1\n")
    assert(comments(value(n, 0)).isEmpty)
    assert(comments(key(n, 1)).isEmpty)
    assertEquals(value(n, 0).asInstanceOf[ScalarNode].value, "one\n\ntwo\n")
  }

  // ---------- rule 5: documents and the edge cases ----------

  test("rule 5: a comment after --- goes to the first node of the document") {
    val n = parse("--- # start\n# own line\na: 1\n")
    assertEquals(block(key(n, 0)), List("# start", "# own line"))
  }

  test("rule 5: comments before the first document marker and before a directive") {
    val n = parse("# header\n%YAML 1.2\n---\na: 1\n")
    assertEquals(block(key(n, 0)), List("# header"))
  }

  test(
    "rule 5: comments between documents: before --- end the previous one, after ... start the next"
  ) {
    val docs =
      parseMany("a: 1\n# end of 1\n---\n# start of 2\nb: 2\n...\n# after the dots\n---\nc: 3\n")
    assertEquals(docs.size, 3)
    assertEquals(end(docs(0)), List("# end of 1"))
    assertEquals(block(key(docs(1), 0)), List("# start of 2"))
    assertEquals(block(key(docs(2), 0)), List("# after the dots"))
  }

  test("rule 5: comments after the last document marker are end comments of the last document") {
    val docs = parseMany("a: 1\n...\n# last\n")
    assertEquals(end(docs.last), List("# last"))
    // parseYaml reads the same document
    assertEquals(end(parse("a: 1\n...\n# last\n")), List("# last"))
  }

  test("rule 5: the document markers of the root are still reported with comments around") {
    val n = parse("# c\n--- a\n# d\n...\n")
    assert(n.presentation.explicitDocumentStart)
    assert(n.presentation.explicitDocumentEnd)
    assertEquals(block(n), List("# c"))
    assertEquals(end(n), List("# d"))
  }

  test("rule 5: a comment between a key and its block value on the next line") {
    val n = parse("a:\n  # between\n  b: 1\n")
    assertEquals(block(key(value(n, 0), 0)), List("# between"))
    assert(comments(key(n, 0)).isEmpty)
  }

  test(
    "rule 5: in a flow collection: own line before an element is a block comment, after it inline, before the bracket an end comment"
  ) {
    val n  = parse("[\n  # about a\n  a, # after a\n  b\n  # last\n  ]\n")
    val xs = items(n)
    assertEquals(block(xs(0)), List("# about a"))
    assertEquals(inl(xs(0)), Some(" after a"))
    assert(comments(xs(1)).isEmpty)
    assertEquals(end(n), List("# last"))
  }

  // ---------- rule 6: aliases ----------

  test("rule 6: an alias is the shared node and does not take comments; they go to the next node") {
    val n = parse("a: &x [1]\n# about b\nb: *x # about the alias\nc: 3\n")
    val a = value(n, 0)
    assert(value(n, 1) eq a, "the alias is still the same object")
    assert(comments(a).isEmpty, "not on the shared node")
    assertEquals(block(key(n, 1)), List("# about b"))
    assertEquals(block(key(n, 2)), List("# about the alias"))
  }

  test("rule 6: the comment of an alias that ends a collection becomes its end comment") {
    val n = parse("- &x a\n- *x # last\n")
    assert(comments(items(n)(1)).isEmpty)
    assertEquals(end(n), List("# last"))
  }

  // ---------- what is not a comment ----------

  test("a # without a blank before it, in quotes, or in a block scalar is not a comment") {
    val n =
      parse("a: b#c\nu: http://x.org/#frag\nq: \"x # y\"\ns: 'p # q'\nb: |\n  # text\n  more\n")
    assertEquals(
      n.as[Map[String, String]],
      Right(
        Map(
          "a" -> "b#c",
          "u" -> "http://x.org/#frag",
          "q" -> "x # y",
          "s" -> "p # q",
          "b" -> "# text\nmore\n"
        )
      )
    )
    def none(x: Node): Boolean = x match {
      case m: MappingNode =>
        comments(m).isEmpty && m.mappings.forall { case (k, v) => none(k) && none(v) }
      case s: SequenceNode => comments(s).isEmpty && s.nodes.forall(none)
      case other           => comments(other).isEmpty
    }
    assert(none(n))
  }

  test("CRLF line breaks") {
    val n = parse("# head\r\n\r\na: 1 # one\r\n# before b\r\nb: 2\r\n# end\r\n")
    assertEquals(block(key(n, 0)), List("# head", "<blank>"))
    assertEquals(comments(value(n, 0)).inline.map(_.text), Some(" one"))
    assertEquals(block(key(n, 1)), List("# before b"))
    assertEquals(end(n), List("# end"))
  }

  // ---------- the setting ----------

  test("off (the default): no comments in the nodes and none in the events") {
    val src = "# head\na: 1 # one\n\n# end\n"
    val n   = parseYaml(src).toOption.get
    assert(comments(n).isEmpty && comments(key(n, 0)).isEmpty && comments(value(n, 0)).isEmpty)
    val events = ParserImpl(Tokenizer.make(src)).getEvents().toOption.get.map(_.kind)
    assert(!events.exists(k => k.isInstanceOf[EventKind.Comment] || (k eq EventKind.BlankLine)))
  }

  test(
    "on: the parser emits Comment and BlankLine events right before the event that follows them"
  ) {
    val src = "# head\na: 1 # one\n\nb: 2\n"
    val kinds =
      ParserImpl(Tokenizer.make(src, true), on).getEvents().toOption.get.map(_.kind).collect {
        case c: EventKind.Comment => s"comment(${c.text},inline=${c.inline})"
        case EventKind.BlankLine  => "blank"
        case _: EventKind.Scalar  => "scalar"
      }
    assertEquals(
      kinds,
      List(
        "comment( head,inline=false)",
        "scalar",
        "scalar",
        "comment( one,inline=true)",
        "blank",
        "scalar",
        "scalar"
      )
    )
  }

  test("comments do not change equality or hashing, but sameAs sees them") {
    val src   = "# head\na: 1 # one\n"
    val withC = parse(src)
    val plain = parseYaml(src).toOption.get
    assertEquals(withC, plain)
    assertEquals(withC.hashCode, plain.hashCode)
    assert(!withC.sameAs(plain))
    assert(withC.sameAs(parse(src)))
    assert(!withC.sameAs(parse("# other\na: 1 # one\n")))
  }

  test("comments on, the same content for the other options and limits") {
    val deep = "# c\n" + ("[" * 60) + ("]" * 60)
    assert(parseYaml(deep)(on).isLeft)
    assert(parseYaml(deep)(on.withMaxNestingDepth(100)).isRight)
    assert(parseYaml("a: 1 # x\na: 2 # y\n")(on).isLeft)
    assertEquals(
      parseYaml("a: 1 # x\na: 2 # y\n")(on.withDuplicateKeys(DuplicateKeys.KeepLast)).toOption.map(
        n => value(n, 0)
      ),
      Some(ScalarNode("2"))
    )
    assert(parseYaml("a\n---\nb # c\n")(on).isLeft)
    assertEquals(
      parseYaml("a # first\n---\nb # second\n")(
        on.withMultipleDocuments(MultipleDocuments.KeepLast)
      ).toOption.flatMap(inl),
      Some(" second")
    )
  }

  test("the setting: default off, withComments, equality and toString") {
    assert(!ParseSettings.default.comments)
    assert(on.comments)
    assertNotEquals(on, ParseSettings.default)
    assertEquals(on.withComments(false), ParseSettings.default)
    assert(on.toString.contains("comments = true"), on.toString)
  }

  test("a stream of comments and blank lines only: an empty node that carries them") {
    val n = parse("# only a comment\n\n# another\n")
    assertEquals(n, ScalarNode("", Tag.nullTag): Node)
    assertEquals(block(n), List("# only a comment", "<blank>", "# another"))
    assertEquals(parseMany("# only a comment\n"), Nil)
  }

  test("an empty document takes the comments around it") {
    val n = parse("# before\n---\n# in\n...\n# after\n")
    assertEquals(n, ScalarNode("", Tag.nullTag): Node)
    assertEquals(block(n), List("# before", "# in"))
    assertEquals(end(n), List("# after"))
  }

  test(
    "the comment of an empty value pair, flow single pair and nested sequences all attach somewhere and nothing is lost"
  ) {
    def texts(n: Node): List[String] = {
      val c   = comments(n)
      val own = (c.block ++ c.inline.toList ++ c.end).filterNot(_.isBlankLine).map(_.text)
      val below = n match {
        case m: MappingNode  => m.mappings.toList.flatMap { case (k, v) => texts(k) ++ texts(v) }
        case s: SequenceNode => s.nodes.toList.flatMap(texts)
        case _               => Nil
      }
      own ++ below
    }
    val src =
      "# 1\na: # 2\n  - b # 3\n  # 4\n  - [c, # 5\n     d: e] # 6\n# 7\nf: *x # 8\n".replace(
        "f: *x",
        "f: g"
      ) + "# 9\n"
    assertEquals(texts(parse(src)).sorted, (1 to 9).map(i => s" $i").toList.sorted)
  }
}
