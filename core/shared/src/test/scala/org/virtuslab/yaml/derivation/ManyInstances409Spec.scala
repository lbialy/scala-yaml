// Ported from kubuszok/kindlings: yaml-derivation/src/test/scala/hearth/kindlings/yamlderivation/ManyInstances409Spec.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml
package derivation

import hearth.MacroSuite

/** Issue #409: sealed traits with hundreds of subtypes that all have an instance of their own: the instances are cached
  * as block-local `lazy val`s, one per subtype, all read by the root's dispatch, which exceeded the JVM's 254
  * parameters.
  */
final class ManyInstances409Spec extends MacroSuite {
  test("encoder and decoder round-trip") {
    List[ManyInst409](ManyInst409.K1(), ManyInst409.O1, ManyInst409.O100, ManyInst409.O251)
      .foreach { v =>
        assert(ManyInst409DecUse.instance.construct(ManyInst409EncUse.instance.asNode(v)).isRight)
      }
  }
}
