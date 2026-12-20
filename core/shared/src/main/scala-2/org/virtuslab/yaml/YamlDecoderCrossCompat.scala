package org.virtuslab.yaml

import scala.language.experimental.macros

private[yaml] trait YamlDecoderCompanionCrossCompat {

  /** Derives a decoder. The [[YamlConfig]] in implicit scope (default: [[YamlConfig.default]]) configures it. */
  def derived[T]: YamlDecoder[T] =
    macro internal.derivation.compiletime.DecoderMacros.deriveDecoderImpl[T]

  /** Derives a decoder for any supported type, with the [[YamlConfig]] in implicit scope (same as `derived`). */
  def derive[T](implicit config: YamlConfig): YamlDecoder[T] =
    macro internal.derivation.compiletime.DecoderMacros.deriveDecoderWithConfigImpl[T]

  /** Decodes `node` as `A` without building a decoder instance. Works for any type that can be derived. */
  def decode[A](node: Node)(implicit config: YamlConfig): Either[ConstructError, A] =
    macro internal.derivation.compiletime.DecoderMacros.deriveInlineDecodeImpl[A]

  /** Parses `yaml` and decodes it as `A`. */
  def fromYamlString[A](yaml: String)(implicit config: YamlConfig): Either[YamlError, A] =
    macro internal.derivation.compiletime.DecoderMacros.deriveInlineFromYamlStringImpl[A]
}
