// Ported from kubuszok/kindlings: yaml-derivation/src/test/scalajvm/hearth/kindlings/yamlderivation/UnreferencedJavaEnumJvmSpec.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml
package derivation

import hearth.MacroSuite
import org.virtuslab.yaml.Node.ScalarNode

final case class YamlUnrefEnumHolder(mode: java.nio.file.AccessMode)

// `java.nio.file.AccessMode`'s constants are never referred to by the code of this test module: on Scala 3 such a Java
// enum read from a class file had no children for Hearth until they were completed (fixed in Hearth
// 0.4.5-33; this is the regression test). Do not write `AccessMode.READ` & co. in this module's
// tests; values are obtained with `valueOf`.
final class UnreferencedJavaEnumJvmSpec extends MacroSuite {

  test("a JDK enum none of whose constants is referred to is derivable (field and root)") {
    val holder = YamlUnrefEnumHolder(java.nio.file.AccessMode.valueOf("WRITE"))
    YamlDecoder.decode[YamlUnrefEnumHolder](YamlEncoder.encode(holder)) ==> Right(holder)
    YamlEncoder
      .encode[java.nio.file.AccessMode](java.nio.file.AccessMode.valueOf("READ")) ==> ScalarNode(
      "READ"
    )
    YamlDecoder.decode[java.nio.file.AccessMode](ScalarNode("EXECUTE")).map(_.name) ==> Right(
      "EXECUTE"
    )
  }
}
