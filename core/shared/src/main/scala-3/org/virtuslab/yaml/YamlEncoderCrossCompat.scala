package org.virtuslab.yaml

import scala.deriving.Mirror
import scala.quoted.*

import org.virtuslab.yaml.internal.derivation.compiletime.EncoderMacros

private[yaml] trait YamlEncoderCrossCompanionCompat {

  /** Derives an encoder. The [[YamlConfig]] in implicit scope (default: [[YamlConfig.default]]) configures it. */
  inline def derived[T](using m: Mirror.Of[T]): YamlEncoder[T] = ${
    EncoderMacros.deriveEncoderImpl[T]
  }
}
