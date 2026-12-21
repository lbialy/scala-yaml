// Ported from kubuszok/kindlings: yaml-derivation/src/test/scala/hearth/kindlings/yamlderivation/manyInstances409EncUse.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml
package derivation

object ManyInst409EncUse {
  val instance: YamlEncoder[ManyInst409] = YamlEncoder.derive[ManyInst409]
}
