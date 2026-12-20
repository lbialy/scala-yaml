// Adapted from kubuszok/kindlings: yaml-derivation/src/main/scala-2/hearth/kindlings/yamlderivation/syntax.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml

import scala.language.experimental.macros

package object syntax {

  implicit class YamlWriteOps[A](private val value: A) extends AnyVal {

    /** Encodes the value and prints it as YAML, with the [[YamlConfig]] in implicit scope. */
    def toYamlString(implicit config: YamlConfig): String =
      macro internal.derivation.compiletime.EncoderMacros.deriveInlineToYamlStringOpsImpl[A]
  }

  implicit class YamlReadOps(private val yaml: String) extends AnyVal {

    /** Parses the string and decodes it as `A`, with the [[YamlConfig]] in implicit scope. */
    def fromYamlString[A](implicit config: YamlConfig): Either[YamlError, A] =
      macro internal.derivation.compiletime.DecoderMacros.deriveInlineFromYamlStringOpsImpl[A]
  }
}
