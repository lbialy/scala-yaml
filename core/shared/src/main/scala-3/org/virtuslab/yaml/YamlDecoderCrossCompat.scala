package org.virtuslab.yaml

import scala.deriving.Mirror
import scala.quoted.*

import org.virtuslab.yaml.internal.derivation.compiletime.DecoderMacros

private[yaml] trait YamlDecoderCompanionCrossCompat {

  /** Derives a decoder. The [[YamlConfig]] in implicit scope (default: [[YamlConfig.default]]) configures it. */
  inline def derived[T](using m: Mirror.Of[T]): YamlDecoder[T] = ${
    DecoderMacros.deriveDecoderImpl[T]
  }

  /** Derives a decoder for any supported type (also those without a `Mirror`: opaque types, value classes, `Array`s,
    * Java enums, ...), with the [[YamlConfig]] in implicit scope.
    */
  inline def derive[T](using config: YamlConfig): YamlDecoder[T] = ${
    DecoderMacros.deriveDecoderWithConfigImpl[T]('config)
  }

  /** Decodes `node` as `A` without building a decoder instance. Works for any type that can be derived. */
  inline def decode[A](node: Node)(using config: YamlConfig): Either[ConstructError, A] = ${
    DecoderMacros.deriveInlineDecodeImpl[A]('node, 'config)
  }

  /** Parses `yaml` and decodes it as `A`. */
  inline def fromYamlString[A](yaml: String)(using config: YamlConfig): Either[YamlError, A] = ${
    DecoderMacros.deriveInlineFromYamlStringImpl[A]('yaml, 'config)
  }
}
