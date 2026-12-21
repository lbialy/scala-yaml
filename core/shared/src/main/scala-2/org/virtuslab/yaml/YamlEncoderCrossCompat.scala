package org.virtuslab.yaml

import scala.language.experimental.macros

private[yaml] trait YamlEncoderCrossCompanionCompat {

  /** Derives an encoder. The [[YamlConfig]] in implicit scope (default: [[YamlConfig.default]]) configures it. */
  def derived[T]: YamlEncoder[T] =
    macro internal.derivation.compiletime.EncoderMacros.deriveEncoderImpl[T]

  /** Derives an encoder for any supported type, with the [[YamlConfig]] in implicit scope (same as `derived`). */
  def derive[T](implicit config: YamlConfig): YamlEncoder[T] =
    macro internal.derivation.compiletime.EncoderMacros.deriveEncoderWithConfigImpl[T]

  /** Encodes `value` to a [[Node]] without building an encoder instance. Works for any type that can be derived. */
  def encode[A](value: A)(implicit config: YamlConfig): Node =
    macro internal.derivation.compiletime.EncoderMacros.deriveInlineEncodeImpl[A]

  /** Encodes `value` and prints it as YAML. */
  def toYamlString[A](value: A)(implicit config: YamlConfig): String =
    macro internal.derivation.compiletime.EncoderMacros.deriveInlineToYamlStringImpl[A]
}
