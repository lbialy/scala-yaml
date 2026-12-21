// Ported from kubuszok/kindlings: yaml-derivation/src/test/scala-3/hearth/kindlings/yamlderivation/StaticConfigInstances.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml
package derivation

// Instances derived with configurations known at compile time (passed explicitly: a Scala 2 macro cannot read the
// definition of an implicit val), so that only the applicable sum dispatch is generated. The Scala 2 and Scala 3
// versions differ only in how the configuration is passed.

/** Instances of `YamlScopedSum`/`YamlScopedEnum` with configurations known at compile time. */
object YamlStaticConfigSumInstances {
  sealed trait StaticInstances {
    val encoder: YamlEncoder[YamlScopedSum]
    val decoder: YamlDecoder[YamlScopedSum]
    val enumEncoder: YamlEncoder[YamlScopedEnum]
    val enumDecoder: YamlDecoder[YamlScopedEnum]
  }
  object Untagged extends StaticInstances {
    val encoder: YamlEncoder[YamlScopedSum] = YamlEncoder.derive[YamlScopedSum]
    val decoder: YamlDecoder[YamlScopedSum] = YamlDecoder.derive[YamlScopedSum]
    val enumEncoder: YamlEncoder[YamlScopedEnum] =
      YamlEncoder.derive[YamlScopedEnum]
    val enumDecoder: YamlDecoder[YamlScopedEnum] =
      YamlDecoder.derive[YamlScopedEnum]
  }
  object Discriminator extends StaticInstances {
    val encoder: YamlEncoder[YamlScopedSum] =
      YamlEncoder.derive[YamlScopedSum](using YamlConfig(discriminator = Some("type")))
    val decoder: YamlDecoder[YamlScopedSum] =
      YamlDecoder.derive[YamlScopedSum](using YamlConfig(discriminator = Some("type")))
    val enumEncoder: YamlEncoder[YamlScopedEnum] =
      YamlEncoder.derive[YamlScopedEnum](using YamlConfig(discriminator = Some("type")))
    val enumDecoder: YamlDecoder[YamlScopedEnum] =
      YamlDecoder.derive[YamlScopedEnum](using YamlConfig(discriminator = Some("type")))
  }
  object Wrapped extends StaticInstances {
    val encoder: YamlEncoder[YamlScopedSum] =
      YamlEncoder.derive[YamlScopedSum](using YamlConfig(wrappedSubtypes = true))
    val decoder: YamlDecoder[YamlScopedSum] =
      YamlDecoder.derive[YamlScopedSum](using YamlConfig(wrappedSubtypes = true))
    val enumEncoder: YamlEncoder[YamlScopedEnum] =
      YamlEncoder.derive[YamlScopedEnum](using YamlConfig(wrappedSubtypes = true))
    val enumDecoder: YamlDecoder[YamlScopedEnum] =
      YamlDecoder.derive[YamlScopedEnum](using YamlConfig(wrappedSubtypes = true))
  }
  object EnumAsStrings extends StaticInstances {
    val encoder: YamlEncoder[YamlScopedSum] =
      YamlEncoder.derive[YamlScopedSum](using YamlConfig(enumAsStrings = true))
    val decoder: YamlDecoder[YamlScopedSum] =
      YamlDecoder.derive[YamlScopedSum](using YamlConfig(enumAsStrings = true))
    val enumEncoder: YamlEncoder[YamlScopedEnum] =
      YamlEncoder.derive[YamlScopedEnum](using YamlConfig(enumAsStrings = true))
    val enumDecoder: YamlDecoder[YamlScopedEnum] =
      YamlDecoder.derive[YamlScopedEnum](using YamlConfig(enumAsStrings = true))
  }
}

/** Instances of a sealed trait with 50 subtypes with configurations known at compile time. */
object YamlWideSumStaticInstances {
  object Discriminator {
    val encoder: YamlEncoder[WideSum] =
      YamlEncoder.derive[WideSum](using YamlConfig(discriminator = Some("type")))
    val decoder: YamlDecoder[WideSum] =
      YamlDecoder.derive[WideSum](using YamlConfig(discriminator = Some("type")))
  }
  object Wrapped {
    val encoder: YamlEncoder[WideSum] =
      YamlEncoder.derive[WideSum](using YamlConfig(wrappedSubtypes = true))
    val decoder: YamlDecoder[WideSum] =
      YamlDecoder.derive[WideSum](using YamlConfig(wrappedSubtypes = true))
  }
  object Untagged {
    val encoder: YamlEncoder[WideSum] = YamlEncoder.derive[WideSum]
    val decoder: YamlDecoder[WideSum] = YamlDecoder.derive[WideSum]
  }
}

/** `ErrPerson` decoders with the decoding-error mode known at compile time (see DecodingErrorModesSpec). */
object YamlStaticErrorModeInstances {
  val failFast: YamlDecoder[ErrPerson] =
    YamlDecoder.derive[ErrPerson](using YamlConfig().withFailFastErrors)
  val accumulating: YamlDecoder[ErrPerson] =
    YamlDecoder.derive[ErrPerson](using YamlConfig().withAccumulatingErrors)
}
