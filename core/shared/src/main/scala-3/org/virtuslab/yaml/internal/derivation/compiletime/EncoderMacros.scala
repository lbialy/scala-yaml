// Adapted from kubuszok/kindlings: yaml-derivation/src/main/scala-3/hearth/kindlings/yamlderivation/internal/compiletime/EncoderMacros.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml.internal.derivation.compiletime

import hearth.MacroCommonsScala3
import org.virtuslab.yaml.{Node, YamlConfig, YamlEncoder}
import scala.quoted.*

final private[yaml] class EncoderMacros(q: Quotes)
    extends MacroCommonsScala3(using q),
      AnnotationSupport,
      LoadStandardExtensionsOnce,
      EncoderMacrosImpl
private[yaml] object EncoderMacros {

  def deriveInlineEncodeImpl[A: Type](
      value: Expr[A],
      config: Expr[YamlConfig]
  )(using q: Quotes): Expr[Node] =
    new EncoderMacros(q).deriveInlineEncode[A](value, config)

  def deriveInlineToYamlStringImpl[A: Type](
      value: Expr[A],
      config: Expr[YamlConfig]
  )(using q: Quotes): Expr[String] =
    new EncoderMacros(q).deriveInlineToYamlString[A](value, config)

  def deriveEncoderWithConfigImpl[A: Type](config: Expr[YamlConfig])(using
      q: Quotes
  ): Expr[YamlEncoder[A]] =
    new EncoderMacros(q).deriveEncoderTypeClass[A](config)

  def deriveEncoderImpl[A: Type](using q: Quotes): Expr[YamlEncoder[A]] = {
    val m = new EncoderMacros(q)
    m.deriveEncoderTypeClass[A](m.summonConfig)
  }
}
