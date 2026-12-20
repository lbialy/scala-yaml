// Adapted from kubuszok/kindlings: yaml-derivation/src/main/scala-2/hearth/kindlings/yamlderivation/internal/compiletime/DecoderMacros.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml.internal.derivation.compiletime

import hearth.MacroCommonsScala2
import org.virtuslab.yaml.{YamlConfig, YamlDecoder}
import scala.reflect.macros.blackbox

final private[yaml] class DecoderMacros(val c: blackbox.Context)
    extends MacroCommonsScala2
    with AnnotationSupport
    with LoadStandardExtensionsOnce
    with DecoderMacrosImpl {

  def deriveDecoderImpl[A: c.WeakTypeTag]: c.Expr[YamlDecoder[A]] =
    deriveDecoderTypeClass[A](summonConfig).asInstanceOf[c.Expr[YamlDecoder[A]]]
}
