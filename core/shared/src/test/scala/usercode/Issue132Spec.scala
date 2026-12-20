// Ported from kubuszok/kindlings: yaml-derivation/src/test/scala/usercode/Issue132Spec.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package usercode

import hearth.MacroSuite
import org.virtuslab.yaml.YamlCodec

/** Regression test for [[https://github.com/kubuszok/kindlings/issues/132 kindlings#132]]. */
final class Issue132Spec extends MacroSuite {
  import Issue132Spec.*

  test("derives YamlCodec for external sealed trait containing map of case classes") {
    val codec = Issue132RootConfig.rootCodec
    val original = Issue132RootConfig(
      Issue132NestedConfig.WithCollection(
        Map("item" -> Issue132ItemConfig("value"))
      )
    )

    codec.construct(codec.asNode(original)) ==> Right(original)
  }
}

object Issue132Spec {

  sealed trait Issue132NestedConfig extends Product with Serializable

  object Issue132NestedConfig {
    final case class WithCollection(items: Map[String, Issue132ItemConfig])
        extends Issue132NestedConfig
    final case class Disabled(reason: String) extends Issue132NestedConfig
  }

  final case class Issue132ItemConfig(value: String)

  final case class Issue132RootConfig(nested: Issue132NestedConfig)

  object Issue132RootConfig {
    implicit val rootCodec: YamlCodec[Issue132RootConfig] =
      YamlCodec.derive[Issue132RootConfig]
  }
}
