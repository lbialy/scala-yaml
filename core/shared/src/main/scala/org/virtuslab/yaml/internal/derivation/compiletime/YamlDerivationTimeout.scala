// Ported from kubuszok/kindlings: yaml-derivation/src/main/scala/hearth/kindlings/yamlderivation/internal/compiletime/YamlDerivationTimeout.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
// Modified for scala-yaml: package names, Scala 3.3 / released-API adjustments.
package org.virtuslab.yaml.internal.derivation.compiletime

trait YamlDerivationTimeout
    extends org.virtuslab.yaml.internal.derivation.commons.DerivationTimeout {
  this: hearth.MacroCommons =>
  override protected def derivationSettingsNamespace: String = "yamlDerivation"
}
