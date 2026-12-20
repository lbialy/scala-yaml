// Ported from kubuszok/kindlings: yaml-derivation/src/main/scala/hearth/kindlings/yamlderivation/internal/runtime/YamlDerivationFactories.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
// Modified for scala-yaml: package names, Scala 3.3 / released-API adjustments.
package org.virtuslab.yaml.internal.derivation.runtime

import org.virtuslab.yaml.{YamlCodec, YamlDecoder, YamlEncoder}
import org.virtuslab.yaml.{ConstructError, LoadSettings, Node}

object YamlDerivationFactories {

  def encoderInstance[A](asNodeFn: A => Node): YamlEncoder[A] =
    new YamlEncoder[A] {
      def asNode(obj: A): Node = asNodeFn(obj)
    }

  def decoderInstance[A](constructFn: Node => Either[ConstructError, A]): YamlDecoder[A] =
    new YamlDecoder[A] {
      def construct(node: Node)(implicit
          settings: LoadSettings = LoadSettings.empty
      ): Either[ConstructError, A] =
        constructFn(node)
    }

  def codecInstance[A](
      asNodeFn: A => Node,
      constructFn: Node => Either[ConstructError, A]
  ): YamlCodec[A] =
    new YamlCodec[A] {
      def asNode(obj: A): Node = asNodeFn(obj)
      def construct(node: Node)(implicit
          settings: LoadSettings = LoadSettings.empty
      ): Either[ConstructError, A] =
        constructFn(node)
    }
}
