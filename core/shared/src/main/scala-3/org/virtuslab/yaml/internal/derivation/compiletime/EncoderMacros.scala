// Adapted from kubuszok/kindlings: yaml-derivation/src/main/scala-3/hearth/kindlings/yamlderivation/internal/compiletime/EncoderMacros.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml.internal.derivation.compiletime

import hearth.MacroCommonsScala3
import org.virtuslab.yaml.{YamlConfig, YamlEncoder}
import scala.quoted.*

final private[yaml] class EncoderMacros(q: Quotes)
    extends MacroCommonsScala3(using q),
      AnnotationSupport,
      LoadStandardExtensionsOnce,
      EncoderMacrosImpl
private[yaml] object EncoderMacros {

  def deriveEncoderImpl[A: Type](using q: Quotes): Expr[YamlEncoder[A]] = {
    val m = new EncoderMacros(q)
    m.deriveEncoderTypeClass[A](m.summonConfig)
  }
}
