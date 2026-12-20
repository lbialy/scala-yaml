// Ported from kubuszok/kindlings: yaml-derivation/src/test/scala/hearth/kindlings/yamlderivation/ListConsSpec.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml
package derivation

import hearth.MacroSuite

final case class YConsBox(xs: ::[Int])
final case class YListBox(xs: List[Int])

/** `::` (a non-empty `List`) is a collection (Hearth's `IsCollection` provider): a YAML sequence, rejected when empty.
  */
final class ListConsSpec extends MacroSuite {

  group("::") {

    test("is encoded as a sequence and decoded back") {
      val value = YConsBox(::(1, List(2, 3)))
      val node  = YamlEncoder.encode(value)
      node ==> YamlEncoder.encode(YListBox(List(1, 2, 3)))
      YamlDecoder.decode[YConsBox](node) ==> Right(value)
    }

    test("an empty sequence is rejected") {
      assert(YamlDecoder.decode[YConsBox](YamlEncoder.encode(YListBox(Nil))).isLeft)
    }
  }
}
