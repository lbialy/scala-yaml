// Ported from kubuszok/kindlings: yaml-derivation/src/test/scalajvm/hearth/kindlings/yamlderivation/KindlingsYamlEncoderJvmSpec.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml
package derivation

import hearth.MacroSuite
import org.virtuslab.yaml.Node.ScalarNode

final class KindlingsYamlEncoderJvmSpec extends MacroSuite {

  group("YamlEncoder (JVM-only)") {

    group("Java enum (enumAsStrings)") {

      test("encode Java enum value as string") {
        implicit val config: YamlConfig = YamlConfig(enumAsStrings = true)
        YamlEncoder.encode[JavaColor](JavaColor.RED) ==> ScalarNode("RED")
      }

      test("encode all Java enum values as strings") {
        implicit val config: YamlConfig = YamlConfig(enumAsStrings = true)
        YamlEncoder.encode[JavaColor](JavaColor.GREEN) ==> ScalarNode("GREEN")
        YamlEncoder.encode[JavaColor](JavaColor.BLUE) ==> ScalarNode("BLUE")
      }

      test("Java enum with name transform") {
        implicit val config: YamlConfig =
          YamlConfig(enumAsStrings = true, transformConstructorNames = _.toLowerCase)
        YamlEncoder.encode[JavaColor](JavaColor.RED) ==> ScalarNode("red")
      }
    }
  }
}
