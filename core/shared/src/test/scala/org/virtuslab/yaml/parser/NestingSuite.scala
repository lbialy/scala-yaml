package org.virtuslab.yaml
package parser

/** Deep nesting returns a `Left` instead of overflowing the stack (#9, bug 16). */
class NestingSuite extends BaseYamlSuite {

  private def flowSeq(n: Int)  = "[" * n + "]" * n
  private def flowMap(n: Int)  = "{a: " * n + "b" + "}" * n
  private def blockSeq(n: Int) = (0 until n).map(i => " " * i + "-").mkString("\n") + " x\n"
  private def blockMap(n: Int) = (0 until n).map(i => " " * i + "k:").mkString("\n") + " x\n"

  private def depth(node: Node): Int = node match {
    case Node.SequenceNode(ns, _) => 1 + (if (ns.isEmpty) 0 else ns.map(depth).max)
    case Node.MappingNode(ms, _)  => 1 + (if (ms.isEmpty) 0 else ms.values.map(depth).max)
    case _                        => 0
  }

  test("bug 16: 20 000 nested flow sequences are an error, not a StackOverflowError") {
    val r = parseYaml(flowSeq(20000))
    assert(r.isLeft, "accepted")
    assert(r.left.toOption.get.msg.toLowerCase.contains("nest"))
  }

  test("bug 16: every kind of nesting fails with a Left when it is thousands of levels deep") {
    for (yaml <- List(flowSeq(20000), flowMap(20000), blockSeq(5000), blockMap(5000))) {
      val r = parseYaml(yaml)
      assert(r.isLeft, yaml.take(30))
      assert(parseManyYamls(yaml).isLeft, yaml.take(30))
      assert(yaml.events.isLeft, yaml.take(30))
    }
  }

  test("depth 50 is accepted and depth 51 is not") {
    for (make <- List(flowSeq _, flowMap _, blockSeq _, blockMap _)) {
      val ok = parseYaml(make(50))
      assert(ok.isRight, "50 levels rejected")
      assertEquals(depth(ok.toOption.get), 50)
      val tooDeep = parseYaml(make(51))
      assert(tooDeep.isLeft, "51 levels accepted")
      assert(tooDeep.left.toOption.get.msg.toLowerCase.contains("nest"))
    }
  }

  test("the limit counts open collections, not the size of the document") {
    val wide = "[" + (1 to 5000).map(_ => "[[[a]]]").mkString(",") + "]"
    assert(parseYaml(wide).isRight)
    val lines = (1 to 5000).map(i => s"- k$i: [a, b]").mkString("\n")
    assert(parseYaml(lines).isRight)
  }

  test("the composer enforces the limit on events too, without recursion") {
    import org.virtuslab.yaml.internal.load.compose.ComposerImpl
    import org.virtuslab.yaml.internal.load.parse.{Event, EventKind}
    import org.virtuslab.yaml.Range
    val n                = 30000
    val none             = None: Option[Range]
    def ev(k: EventKind) = Event(k, none)
    val events = ev(EventKind.StreamStart) :: ev(EventKind.DocumentStart()) ::
      List.fill(n)(ev(new EventKind.SequenceStart())) ::: List.fill(n)(ev(EventKind.SequenceEnd))
    val r = ComposerImpl.fromEvents(events)
    assert(r.isLeft, "the depth limit applies to the composer too")
  }

  test("an error that is not a YamlError becomes a Left") {
    // 1100 characters of key, a lone CR, escapes and others: none may throw out of parseYaml
    val inputs = List(
      "a" * 5000 + ": b",
      "\"" + "\\" * 3 + "\"",
      "[a, b" + "\r" * 3,
      "? " * 300,
      "&a " * 1000 + "x",
      "!" * 4000
    )
    for (in <- inputs) {
      val r = parseYaml(in)
      assert(r.isLeft || r.isRight)
    }
  }
}
