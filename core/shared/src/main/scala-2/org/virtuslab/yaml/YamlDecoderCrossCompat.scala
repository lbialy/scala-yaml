package org.virtuslab.yaml

import scala.language.experimental.macros

private[yaml] trait YamlDecoderCompanionCrossCompat {

  /** Derives a decoder. The [[YamlConfig]] in implicit scope (default: [[YamlConfig.default]]) configures it. */
  def derived[T]: YamlDecoder[T] = macro internal.derivation.compiletime.DecoderMacros.deriveDecoderImpl[T]
}
