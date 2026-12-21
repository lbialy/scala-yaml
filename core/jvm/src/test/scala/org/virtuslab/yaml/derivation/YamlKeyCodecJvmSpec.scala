// Ported from kubuszok/kindlings: yaml-derivation/src/test/scalajvm/hearth/kindlings/yamlderivation/YamlKeyCodecJvmSpec.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml
package derivation

import hearth.MacroSuite
import org.virtuslab.yaml.Node
import org.virtuslab.yaml.Node.{MappingNode, ScalarNode}

final case class KeyJavaEnums(byColor: Map[JavaColor, Int])

// Java enums are compiled from Java sources, available on the JVM only
final class YamlKeyCodecJvmSpec extends MacroSuite {

  test("Java enum keys, by their names") {
    val value = KeyJavaEnums(Map(JavaColor.RED -> 1, JavaColor.BLUE -> 2))
    val node: Node = MappingNode(
      Map[Node, Node](
        ScalarNode("byColor") -> MappingNode(
          Map[Node, Node](
            ScalarNode("RED")  -> ScalarNode("1"),
            ScalarNode("BLUE") -> ScalarNode("2")
          )
        )
      )
    )
    YamlEncoder.encode(value) ==> node
    YamlDecoder.decode[KeyJavaEnums](node) ==> Right(value)
  }
}
