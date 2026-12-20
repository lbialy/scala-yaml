// Adapted from kubuszok/kindlings: yaml-derivation/src/main/scala-2/hearth/kindlings/yamlderivation/internal/compiletime/EncoderMacros.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml.internal.derivation.compiletime

import hearth.MacroCommonsScala2
import org.virtuslab.yaml.{YamlConfig, YamlEncoder}
import scala.reflect.macros.blackbox

final private[yaml] class EncoderMacros(val c: blackbox.Context)
    extends MacroCommonsScala2
    with AnnotationSupport
    with LoadStandardExtensionsOnce
    with EncoderMacrosImpl {

  def deriveEncoderImpl[A: c.WeakTypeTag]: c.Expr[YamlEncoder[A]] =
    deriveEncoderTypeClass[A](summonConfig).asInstanceOf[c.Expr[YamlEncoder[A]]]
}
