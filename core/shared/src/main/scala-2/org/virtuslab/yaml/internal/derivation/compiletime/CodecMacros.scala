// Adapted from kubuszok/kindlings: yaml-derivation/src/main/scala-2/hearth/kindlings/yamlderivation/internal/compiletime/CodecMacros.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml.internal.derivation.compiletime

import hearth.MacroCommonsScala2
import org.virtuslab.yaml.{YamlCodec, YamlConfig}
import scala.reflect.macros.blackbox

final private[yaml] class CodecMacros(val c: blackbox.Context)
    extends MacroCommonsScala2
    with AnnotationSupport
    with LoadStandardExtensionsOnce
    with EncoderMacrosImpl
    with DecoderMacrosImpl
    with CodecMacrosImpl {

  def deriveCodecWithConfigImpl[A: c.WeakTypeTag](
      config: c.Expr[YamlConfig]
  ): c.Expr[YamlCodec[A]] =
    deriveCodecTypeClass[A](config)

  def deriveCodecImpl[A: c.WeakTypeTag]: c.Expr[YamlCodec[A]] =
    deriveCodecTypeClass[A](summonConfig)
}
