// Adapted from kubuszok/kindlings: yaml-derivation/src/main/scala-2/hearth/kindlings/yamlderivation/internal/compiletime/EncoderMacros.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml.internal.derivation.compiletime

import hearth.MacroCommonsScala2
import org.virtuslab.yaml.{Node, YamlConfig, YamlEncoder}
import scala.reflect.macros.blackbox

final private[yaml] class EncoderMacros(val c: blackbox.Context)
    extends MacroCommonsScala2
    with AnnotationSupport
    with LoadStandardExtensionsOnce
    with EncoderMacrosImpl {

  def deriveInlineEncodeImpl[A: c.WeakTypeTag](
      value: c.Expr[A]
  )(config: c.Expr[YamlConfig]): c.Expr[Node] = deriveInlineEncode[A](value, config)

  def deriveInlineToYamlStringImpl[A: c.WeakTypeTag](
      value: c.Expr[A]
  )(config: c.Expr[YamlConfig]): c.Expr[String] = deriveInlineToYamlString[A](value, config)

  def deriveEncoderWithConfigImpl[A: c.WeakTypeTag](
      config: c.Expr[YamlConfig]
  ): c.Expr[YamlEncoder[A]] =
    deriveEncoderTypeClass[A](config).asInstanceOf[c.Expr[YamlEncoder[A]]]

  @scala.annotation.nowarn("msg=unchecked")
  def deriveInlineToYamlStringOpsImpl[A: c.WeakTypeTag](
      config: c.Expr[YamlConfig]
  ): c.Expr[String] = {
    val value = c.Expr[A](c.prefix.tree match {
      case c.universe.Apply(_, List(arg)) => arg
      case other => c.abort(c.enclosingPosition, s"Unexpected prefix: $other")
    })
    deriveInlineToYamlString[A](value, config)
  }

  def deriveEncoderImpl[A: c.WeakTypeTag]: c.Expr[YamlEncoder[A]] =
    deriveEncoderTypeClass[A](summonConfig).asInstanceOf[c.Expr[YamlEncoder[A]]]
}
