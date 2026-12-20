package org.virtuslab.yaml

import scala.deriving.Mirror
import scala.quoted.*

import org.virtuslab.yaml.internal.derivation.compiletime.EncoderMacros

private[yaml] trait YamlEncoderCrossCompanionCompat {

  /** Derives an encoder. The [[YamlConfig]] in implicit scope (default: [[YamlConfig.default]]) configures it. */
  inline def derived[T](using m: Mirror.Of[T]): YamlEncoder[T] = ${
    EncoderMacros.deriveEncoderImpl[T]
  }

  /** Derives an encoder for any supported type (also those without a `Mirror`: opaque types, value classes, `Array`s,
    * Java enums, ...), with the [[YamlConfig]] in implicit scope.
    */
  inline def derive[T](using config: YamlConfig): YamlEncoder[T] = ${
    EncoderMacros.deriveEncoderWithConfigImpl[T]('config)
  }

  /** Encodes `value` to a [[Node]] without building an encoder instance. Works for any type that can be derived. */
  inline def encode[A](inline value: A)(using config: YamlConfig): Node = ${
    EncoderMacros.deriveInlineEncodeImpl[A]('value, 'config)
  }

  /** Encodes `value` and prints it as YAML. */
  inline def toYamlString[A](inline value: A)(using config: YamlConfig): String = ${
    EncoderMacros.deriveInlineToYamlStringImpl[A]('value, 'config)
  }
}
