// Ported from kubuszok/kindlings: yaml-derivation/src/test/scalajvm/hearth/kindlings/yamlderivation/KindlingsYamlDecoderJvmSpec.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml
package derivation

import hearth.MacroSuite
import org.virtuslab.yaml.Node.ScalarNode

final class KindlingsYamlDecoderJvmSpec extends MacroSuite {

  group("YamlDecoder (JVM-only)") {

    group("Java enum decoder (enumAsStrings)") {

      test("decode Java enum value from string") {
        implicit val config: YamlConfig = YamlConfig(enumAsStrings = true)
        YamlDecoder.decode[JavaColor](ScalarNode("RED")) ==> Right(JavaColor.RED: JavaColor)
      }

      test("decode all Java enum values from strings") {
        implicit val config: YamlConfig = YamlConfig(enumAsStrings = true)
        YamlDecoder.decode[JavaColor](ScalarNode("GREEN")) ==> Right(JavaColor.GREEN: JavaColor)
        YamlDecoder.decode[JavaColor](ScalarNode("BLUE")) ==> Right(JavaColor.BLUE: JavaColor)
      }

      test("Java enum with name transform") {
        implicit val config: YamlConfig =
          YamlConfig(enumAsStrings = true, transformConstructorNames = _.toLowerCase)
        YamlDecoder.decode[JavaColor](ScalarNode("red")) ==> Right(JavaColor.RED: JavaColor)
      }
    }
  }
}
