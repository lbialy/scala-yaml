// Adapted from kubuszok/kindlings: yaml-derivation/src/main/scala-3/hearth/kindlings/yamlderivation/internal/compiletime/DecoderMacros.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml.internal.derivation.compiletime

import hearth.MacroCommonsScala3
import org.virtuslab.yaml.{YamlConfig, YamlDecoder}
import scala.quoted.*

final private[yaml] class DecoderMacros(q: Quotes)
    extends MacroCommonsScala3(using q),
      AnnotationSupport,
      LoadStandardExtensionsOnce,
      DecoderMacrosImpl
private[yaml] object DecoderMacros {

  def deriveDecoderImpl[A: Type](using q: Quotes): Expr[YamlDecoder[A]] = {
    val m = new DecoderMacros(q)
    m.deriveDecoderTypeClass[A](m.summonConfig)
  }
}
