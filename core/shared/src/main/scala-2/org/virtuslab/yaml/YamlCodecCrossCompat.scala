package org.virtuslab.yaml

import scala.language.experimental.macros

private[yaml] trait YamlCodecCompanionCrossCompat {

  /** Derives a codec. The [[YamlConfig]] in implicit scope (default: [[YamlConfig.default]]) configures it. */
  def derived[T]: YamlCodec[T] =
    macro internal.derivation.compiletime.CodecMacros.deriveCodecImpl[T]

  /** Derives a codec for any supported type, with the [[YamlConfig]] in implicit scope (same as `derived`). */
  def derive[T](implicit config: YamlConfig): YamlCodec[T] =
    macro internal.derivation.compiletime.CodecMacros.deriveCodecWithConfigImpl[T]
}
