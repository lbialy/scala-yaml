// Ported from kubuszok/kindlings: yaml-derivation/src/main/scala/hearth/kindlings/yamlderivation/internal/compiletime/CodecMacrosImpl.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
// Modified for scala-yaml: package names, Scala 3.3 / released-API adjustments.
package org.virtuslab.yaml.internal.derivation.compiletime

import hearth.MacroCommons
import hearth.std.*

import org.virtuslab.yaml.{YamlCodec, YamlConfig}
import org.virtuslab.yaml.internal.derivation.runtime.YamlDerivationUtils
import org.virtuslab.yaml.{YamlDecoder, YamlEncoder}

trait CodecMacrosImpl {
  this: MacroCommons & StdExtensions & AnnotationSupport & LoadStandardExtensionsOnce &
    EncoderMacrosImpl & DecoderMacrosImpl =>

  @scala.annotation.nowarn("msg=is never used")
  def deriveCodecTypeClass[A: Type](configExpr: Expr[YamlConfig]): Expr[YamlCodec[A]] = {
    implicit val YamlCodecA: Type[YamlCodec[A]] = CTypes.YamlCodec[A]

    // Step 1: Derive YamlEncoder[A]
    val encoderExpr: Expr[YamlEncoder[A]] =
      deriveEncoderTypeClass[A](configExpr).asInstanceOf[Expr[YamlEncoder[A]]]
    // Step 2: Derive YamlDecoder[A]
    val decoderExpr: Expr[YamlDecoder[A]] =
      deriveDecoderTypeClass[A](configExpr).asInstanceOf[Expr[YamlDecoder[A]]]
    // Step 3: Combine at runtime
    Expr.quote {
      YamlDerivationUtils.yamlCodec[A](
        Expr.splice(encoderExpr),
        Expr.splice(decoderExpr)
      )
    }
  }

  private object CTypes {
    def YamlCodec: Type.Ctor1[YamlCodec] = Type.Ctor1.of[YamlCodec]
  }
}
