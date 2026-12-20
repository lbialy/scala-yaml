package org.virtuslab.yaml

import scala.language.experimental.macros

private[yaml] trait YamlEncoderCrossCompanionCompat {

  /** Derives an encoder. The [[YamlConfig]] in implicit scope (default: [[YamlConfig.default]]) configures it. */
  def derived[T]: YamlEncoder[T] = macro internal.derivation.compiletime.EncoderMacros.deriveEncoderImpl[T]
}
