// Ported from kubuszok/kindlings: yaml-derivation/src/test/scala-2/hearth/kindlings/yamlderivation/ScalaVersionSpecific.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml
package derivation

/** Platform-independent switch for expectations that differ between Scala versions (e.g. the subtype order). */
object ScalaVersionSpecific {
  final val isScala3 = false
}
