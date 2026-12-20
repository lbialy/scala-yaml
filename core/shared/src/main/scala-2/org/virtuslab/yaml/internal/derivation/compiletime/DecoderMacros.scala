// Adapted from kubuszok/kindlings: yaml-derivation/src/main/scala-2/hearth/kindlings/yamlderivation/internal/compiletime/DecoderMacros.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml.internal.derivation.compiletime

import hearth.MacroCommonsScala2
import org.virtuslab.yaml.{ConstructError, Node, YamlConfig, YamlDecoder, YamlError}
import scala.reflect.macros.blackbox

final private[yaml] class DecoderMacros(val c: blackbox.Context)
    extends MacroCommonsScala2
    with AnnotationSupport
    with LoadStandardExtensionsOnce
    with DecoderMacrosImpl {

  def deriveInlineDecodeImpl[A: c.WeakTypeTag](
      node: c.Expr[Node]
  )(config: c.Expr[YamlConfig]): c.Expr[Either[ConstructError, A]] =
    deriveInlineDecode[A](node, config)

  def deriveInlineFromYamlStringImpl[A: c.WeakTypeTag](
      yaml: c.Expr[String]
  )(config: c.Expr[YamlConfig]): c.Expr[Either[YamlError, A]] =
    deriveInlineFromYamlString[A](yaml, config)

  def deriveDecoderWithConfigImpl[A: c.WeakTypeTag](
      config: c.Expr[YamlConfig]
  ): c.Expr[YamlDecoder[A]] =
    deriveDecoderTypeClass[A](config).asInstanceOf[c.Expr[YamlDecoder[A]]]

  @scala.annotation.nowarn("msg=unchecked")
  def deriveInlineFromYamlStringOpsImpl[A: c.WeakTypeTag](
      config: c.Expr[YamlConfig]
  ): c.Expr[Either[YamlError, A]] = {
    val yaml = c.Expr[String](c.prefix.tree match {
      case c.universe.Apply(_, List(arg)) => arg
      case other => c.abort(c.enclosingPosition, s"Unexpected prefix: $other")
    })
    deriveInlineFromYamlString[A](yaml, config)
  }

  def deriveDecoderImpl[A: c.WeakTypeTag]: c.Expr[YamlDecoder[A]] =
    deriveDecoderTypeClass[A](summonConfig).asInstanceOf[c.Expr[YamlDecoder[A]]]
}
