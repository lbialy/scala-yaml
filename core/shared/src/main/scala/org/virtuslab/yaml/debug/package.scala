// Ported from kubuszok/kindlings: yaml-derivation/src/main/scala/hearth/kindlings/yamlderivation/debug/package.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
// Modified for scala-yaml: package names, Scala 3.3 / released-API adjustments.
package org.virtuslab.yaml

// $COVERAGE-OFF$
package object debug {

  /** Import [[YamlEncoder.LogDerivation]] in the scope to preview how the encoder derivation is done.
    *
    * Put outside of [[YamlEncoder]] companion to prevent the implicit from being summoned automatically!
    */
  implicit val logDerivationForYamlEncoder: YamlEncoder.LogDerivation =
    YamlEncoder.LogDerivation

  /** Import [[YamlDecoder.LogDerivation]] in the scope to preview how the decoder derivation is done.
    *
    * Put outside of [[YamlDecoder]] companion to prevent the implicit from being summoned automatically!
    */
  implicit val logDerivationForYamlDecoder: YamlDecoder.LogDerivation =
    YamlDecoder.LogDerivation
}
// $COVERAGE-ON$
