package org.virtuslab.yaml
package parser

import org.virtuslab.yaml.Node.ScalarNode
import org.virtuslab.yaml.TestOps._
import org.virtuslab.yaml.internal.load.parse.Anchor
import org.virtuslab.yaml.internal.load.parse.EventKind._
import org.virtuslab.yaml.internal.load.parse.NodeEventMetadata

class EmptyNodeSpec extends BaseYamlSuite {

  test("untagged empty value has no tag in the event stream") {
    assertEquals(
      "a:\n".events,
      Right(
        List(
          StreamStart,
          DocumentStart(),
          MappingStart(),
          Scalar("a"),
          Scalar("", metadata = NodeEventMetadata.empty),
          MappingEnd,
          DocumentEnd(),
          StreamEnd
        )
      )
    )
  }

  test("explicit tag on an empty value is kept") {
    assertEquals(
      "a: !!str\n".events,
      Right(
        List(
          StreamStart,
          DocumentStart(),
          MappingStart(),
          Scalar("a"),
          Scalar("", metadata = NodeEventMetadata(Tag.str)),
          MappingEnd,
          DocumentEnd(),
          StreamEnd
        )
      )
    )
  }

  test("anchor on an empty value has no tag") {
    assertEquals(
      "a: &x\n".events.map(_.collect { case s: Scalar if s.value.isEmpty => s.metadata }),
      Right(List(NodeEventMetadata(Anchor("x"))))
    )
  }

  test("composer resolves an untagged empty value to null") {
    val ScalarNode(v, tag) =
      (parseYaml("a:\n").orThrow).asInstanceOf[Node.MappingNode].mappings.values.head: @unchecked
    assertEquals(v, "")
    assertEquals(tag, Tag.nullTag)
  }

  test("composer keeps the explicit tag of an empty value") {
    val ScalarNode(v, tag) = (parseYaml("a: !!str\n").orThrow)
      .asInstanceOf[Node.MappingNode]
      .mappings
      .values
      .head: @unchecked
    assertEquals(v, "")
    assertEquals(tag, Tag.str)
  }

  test("decoding: absent value is None, tagged empty is an empty string") {
    assertEquals("a:\n".as[Map[String, Option[String]]], Right(Map("a" -> None)))
    assertEquals("a: !!str\n".as[Map[String, String]], Right(Map("a" -> "")))
    assertEquals("a: !!str\n".as[Map[String, Option[String]]], Right(Map("a" -> Some(""))))
    assertEquals("- \n- x\n".as[List[Option[String]]], Right(List(None, Some("x"))))
  }
}
