// Adapted from kubuszok/kindlings: yaml-derivation/src/main/scala-3/hearth/kindlings/yamlderivation/syntax.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml
package syntax

import org.virtuslab.yaml.internal.derivation.compiletime.{DecoderMacros, EncoderMacros}

extension [A](value: A) {

  /** Encodes the value and prints it as YAML, with the [[YamlConfig]] in implicit scope. */
  inline def toYamlString(using config: YamlConfig): String = ${
    EncoderMacros.deriveInlineToYamlStringImpl[A]('value, 'config)
  }
}

extension (yaml: String) {

  /** Parses the string and decodes it as `A`, with the [[YamlConfig]] in implicit scope. */
  inline def fromYamlString[A](using config: YamlConfig): Either[YamlError, A] = ${
    DecoderMacros.deriveInlineFromYamlStringImpl[A]('yaml, 'config)
  }
}
