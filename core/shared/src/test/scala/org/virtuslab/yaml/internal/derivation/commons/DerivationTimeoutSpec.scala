// Ported from kubuszok/kindlings: derivation-commons/src/test/scala/hearth/kindlings/derivation/compiletime/DerivationTimeoutSpec.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml.internal.derivation.commons

import java.util.concurrent.TimeUnit
import scala.concurrent.duration.FiniteDuration

final class DerivationTimeoutSpec extends hearth.MacroSuite {

  group("DerivationTimeout.Default") {

    test("default timeout is 5 seconds") {
      DerivationTimeout.Default ==> FiniteDuration(5, TimeUnit.SECONDS)
    }

    test("default timeout toSeconds is 5") {
      DerivationTimeout.Default.toSeconds ==> 5L
    }
  }
}
