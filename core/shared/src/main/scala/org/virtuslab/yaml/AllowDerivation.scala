// Ported from kubuszok/kindlings: yaml-derivation/src/main/scala/hearth/kindlings/yamlderivation/AllowDerivation.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
// Modified for scala-yaml: package names, Scala 3.3 / released-API adjustments.
package org.virtuslab.yaml

/** Opt-in marker for the derivation policy (issue kubuszok/kindlings#85). Importing
  * org.virtuslab.yaml.policy.allowDerivationForYamlDerivation permits structural derivation in the current
  * scope under `opt-in` policy with `optInByImport=true`. Kept OUTSIDE implicit scope so it is never summoned
  * automatically.
  */
sealed trait AllowDerivation
object AllowDerivation extends AllowDerivation
