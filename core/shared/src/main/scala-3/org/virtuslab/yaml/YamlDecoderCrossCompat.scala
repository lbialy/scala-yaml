package org.virtuslab.yaml

import scala.deriving.Mirror
import scala.quoted.*

import org.virtuslab.yaml.internal.derivation.compiletime.DecoderMacros

private[yaml] trait YamlDecoderCompanionCrossCompat {

  /** Derives a decoder. The [[YamlConfig]] in implicit scope (default: [[YamlConfig.default]]) configures it. */
  inline def derived[T](using m: Mirror.Of[T]): YamlDecoder[T] = ${
    DecoderMacros.deriveDecoderImpl[T]
  }
}
