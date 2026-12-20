// Adapted from kubuszok/kindlings: yaml-derivation/src/main/scala-3/hearth/kindlings/yamlderivation/internal/compiletime/DecoderMacros.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml.internal.derivation.compiletime

import hearth.MacroCommonsScala3
import org.virtuslab.yaml.{ConstructError, Node, YamlConfig, YamlDecoder, YamlError}
import scala.quoted.*

final private[yaml] class DecoderMacros(q: Quotes)
    extends MacroCommonsScala3(using q),
      AnnotationSupport,
      LoadStandardExtensionsOnce,
      DecoderMacrosImpl
private[yaml] object DecoderMacros {

  def deriveInlineDecodeImpl[A: Type](
      node: Expr[Node],
      config: Expr[YamlConfig]
  )(using q: Quotes): Expr[Either[ConstructError, A]] =
    new DecoderMacros(q).deriveInlineDecode[A](node, config)

  def deriveInlineFromYamlStringImpl[A: Type](
      yaml: Expr[String],
      config: Expr[YamlConfig]
  )(using q: Quotes): Expr[Either[YamlError, A]] =
    new DecoderMacros(q).deriveInlineFromYamlString[A](yaml, config)

  def deriveDecoderWithConfigImpl[A: Type](config: Expr[YamlConfig])(using
      q: Quotes
  ): Expr[YamlDecoder[A]] =
    new DecoderMacros(q).deriveDecoderTypeClass[A](config)

  def deriveDecoderImpl[A: Type](using q: Quotes): Expr[YamlDecoder[A]] = {
    val m = new DecoderMacros(q)
    m.deriveDecoderTypeClass[A](m.summonConfig)
  }
}
