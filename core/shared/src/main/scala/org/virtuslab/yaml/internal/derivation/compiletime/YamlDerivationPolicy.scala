// Ported from kubuszok/kindlings: yaml-derivation/src/main/scala/hearth/kindlings/yamlderivation/internal/compiletime/YamlDerivationPolicy.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
// Modified for scala-yaml: package names, Scala 3.3 / released-API adjustments.
package org.virtuslab.yaml.internal.derivation.compiletime

import hearth.MacroCommons

// $COVERAGE-OFF$
trait YamlDerivationPolicy extends org.virtuslab.yaml.internal.derivation.commons.DerivationPolicy {
  this: MacroCommons =>

  override protected def derivationOptInImportHint: String =
    "import org.virtuslab.yaml.policy.allowDerivationForYamlDerivation"

  override protected def derivationOptInMarker: Option[Expr_??] = {
    implicit val AllowDerivationT: Type[org.virtuslab.yaml.AllowDerivation] =
      Type.of[org.virtuslab.yaml.AllowDerivation]
    Expr.summonImplicit[org.virtuslab.yaml.AllowDerivation].toOption.map(_.as_??)
  }
}
// $COVERAGE-ON$
