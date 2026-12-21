// Ported from kubuszok/kindlings: yaml-derivation/src/test/scala/hearth/kindlings/yamlderivation/SharedSubtypeSpec.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml
package derivation

import hearth.MacroSuite

sealed trait SsRoot
final case class SsBoth(n: Int)  extends SsRoot with SsNested
sealed trait SsNested            extends SsRoot
final case class SsOther(n: Int) extends SsNested

/** A subtype which extends both the derived sealed trait and a sealed trait nested in it. */
final class SharedSubtypeSpec extends MacroSuite {

  implicit private val config: YamlConfig = YamlConfig.default.withWrappedSubtypes

  test("is written under its own name when it comes first (by declaration and by name)") {
    val value: SsRoot = SsBoth(1)
    YamlEncoder.toYamlString[SsRoot](value).trim ==> "SsBoth:\n  n: 1"
    YamlEncoder.toYamlString[SsRoot](SsOther(1)).trim ==> "SsNested:\n  SsOther:\n    n: 1"
  }

  test("can be read both under its own name and inside of the nested sealed trait") {
    YamlDecoder.fromYamlString[SsRoot]("SsBoth:\n  n: 1") ==> Right(SsBoth(1))
    YamlDecoder.fromYamlString[SsRoot]("SsNested:\n  SsBoth:\n    n: 1") ==> Right(SsBoth(1))
  }
}
