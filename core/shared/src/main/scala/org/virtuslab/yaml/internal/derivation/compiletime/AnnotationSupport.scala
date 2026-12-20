// Ported from kubuszok/kindlings: yaml-derivation/src/main/scala/hearth/kindlings/yamlderivation/internal/compiletime/AnnotationSupport.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
// Modified for scala-yaml: package names, Scala 3.3 / released-API adjustments.
package org.virtuslab.yaml.internal.derivation.compiletime

import hearth.MacroCommons
import hearth.std.*

/** Thin delegate re-exporting the shared implementation from derivation-commons. */
trait AnnotationSupport extends org.virtuslab.yaml.internal.derivation.commons.AnnotationSupport {
  this: MacroCommons & StdExtensions =>
}
