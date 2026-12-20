// Ported from kubuszok/kindlings: yaml-derivation/src/test/scala/hearth/kindlings/yamlderivation/DeepDispatchSpec.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml
package derivation

import hearth.MacroSuite

/** Deriving for a sealed trait with 601 subtypes needs a tree as deep as one level per subtype unless the dispatch is
  * flat: it overflowed the stack of the compiler (the repository builds with -Xss4M).
  */
final class DeepDispatchSpec extends MacroSuite {

  test("every kind of subtype survives an encode/decode round trip") {
    // wrapped subtypes: without them the case objects encode alike (an empty mapping)
    implicit val config: YamlConfig = YamlConfig(wrappedSubtypes = true)
    val encoder                     = YamlEncoder.derive[DeepDispatch]
    val decoder                     = YamlDecoder.derive[DeepDispatch]
    List[DeepDispatch](DeepDispatch.K1(1), DeepDispatch.O1, DeepDispatch.O300, DeepDispatch.O600)
      .foreach { value =>
        decoder.construct(encoder.asNode(value)) ==> Right(value)
      }
  }
}
