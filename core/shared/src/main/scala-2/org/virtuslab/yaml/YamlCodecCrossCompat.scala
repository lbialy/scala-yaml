package org.virtuslab.yaml

import scala.language.experimental.macros

private[yaml] trait YamlCodecCompanionCrossCompat {

  /** Derives a codec. The [[YamlConfig]] in implicit scope (default: [[YamlConfig.default]]) configures it. */
  def derived[T]: YamlCodec[T] = macro internal.derivation.compiletime.CodecMacros.deriveCodecImpl[T]
}
