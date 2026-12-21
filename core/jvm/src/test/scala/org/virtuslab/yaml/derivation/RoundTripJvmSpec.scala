// Ported from kubuszok/kindlings: yaml-derivation/src/test/scalajvm/hearth/kindlings/yamlderivation/RoundTripJvmSpec.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml
package derivation

import hearth.MacroSuite

final class RoundTripJvmSpec extends MacroSuite {

  group("RoundTrip (JVM-only)") {

    group("Java enum roundtrip") {

      test("Java enum roundtrip with enumAsStrings") {
        implicit val config: YamlConfig = YamlConfig(enumAsStrings = true)
        val value: JavaColor            = JavaColor.BLUE
        val node                        = YamlEncoder.encode[JavaColor](value)
        YamlDecoder.decode[JavaColor](node) ==> Right(value)
      }
    }
  }
}
