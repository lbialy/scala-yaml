package org.virtuslab.yaml.decoder

import org.virtuslab.yaml._

/** Error messages that carry a source line, against the `stripMargin` templates that define them:
  * lines with margin characters, indentation and other line breaks included.
  */
class ErrorMessageAgreementSuite extends munit.FunSuite {

  private val documents = List(
    "a",
    "  a",
    "- a\n- b",
    "key: |\n  |text\n",
    "|\n  text",
    "a|b",
    "\"  |x\"",
    "[a, |]",
    "k: \"a\\f  |b\"",
    "k: 'a\f  |b'",
    "k: 'a\r  |b'",
    "k: 'a\u2028  |b'",
    "{a: b}",
    "# |\n   value # | comment"
  )

  private def nodes(node: Node): List[Node] = node +: (node match {
    case Node.SequenceNode(children, _) => children.toList.flatMap(nodes)
    case Node.MappingNode(entries, _) =>
      entries.toList.flatMap { case (k, v) => nodes(k) ++ nodes(v) }
    case _ => Nil
  })

  test("Range.errorMsg and the built-in decoders' message for a node of the wrong kind") {
    var checked = 0
    documents.foreach { yaml =>
      parseYaml(yaml).toOption.toList.flatMap(nodes).foreach { node =>
        node.pos.foreach { range =>
          val line = range.input(range.start.line)
          assertEquals(
            range.errorMsg,
            s"""|$line
                |${" " * range.start.column}^""".stripMargin
          )
          val wrong: YamlDecoder[_] =
            if (node.isInstanceOf[Node.ScalarNode]) YamlDecoder.forList[Int] else YamlDecoder.forInt
          val name =
            if (node.isInstanceOf[Node.ScalarNode]) "scala.collection.immutable.List" else "int"
          assertEquals(
            wrong.construct(node).swap.map(_.errorMsg),
            Right(
              s"""|Could't construct $name from ${node.tag.value}
                  |${range.errorMsg}
                  |""".stripMargin
            )
          )
          checked += 1
        }
      }
    }
    assert(checked > 20, checked)
  }
}
