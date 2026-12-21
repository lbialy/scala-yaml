// Ported from kubuszok/kindlings: yaml-derivation/src/test/scala/hearth/kindlings/yamlderivation/manyInstances409DecUse.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml
package derivation

object ManyInst409DecUse {
  val instance: YamlDecoder[ManyInst409] = YamlDecoder.derive[ManyInst409]
}
