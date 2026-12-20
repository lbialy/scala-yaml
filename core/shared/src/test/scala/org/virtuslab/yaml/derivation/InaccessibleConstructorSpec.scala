// Ported from kubuszok/kindlings: yaml-derivation/src/test/scala/hearth/kindlings/yamlderivation/InaccessibleConstructorSpec.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml
package derivation

import hearth.MacroSuite

/** A smart constructor guards the invariant: nothing outside the companion may call the constructor. */
final case class YamlSmartEmail private (value: String)
object YamlSmartEmail {
  def from(s: String): Option[YamlSmartEmail] =
    if (s.contains("@")) Some(new YamlSmartEmail(s)) else None
}

/** Derived inside the companion, where the private constructor is accessible. */
final case class YamlCompanionEmail private (value: String)
object YamlCompanionEmail {
  def apply(s: String): YamlCompanionEmail              = new YamlCompanionEmail(s)
  implicit val decoder: YamlDecoder[YamlCompanionEmail] = YamlDecoder.derive[YamlCompanionEmail]
}

/** Accessible from the whole package (where the specs are). */
final case class YamlPackageEmail private[derivation] (value: String)

final case class YamlUserWithCompanionEmail(name: String, email: YamlCompanionEmail)

final class InaccessibleConstructorSpec extends MacroSuite {

  test("a private constructor, derived outside the companion: a clear derivation error") {
    compileErrors(
      """
      org.virtuslab.yaml.YamlDecoder.derive[org.virtuslab.yaml.derivation.YamlSmartEmail]
      """
    ).check(
      "Cannot construct org.virtuslab.yaml.derivation.YamlSmartEmail",
      "primary constructor is not accessible here, so a YamlDecoder cannot be derived"
    )
  }

  test(
    "a private constructor, derived inside the companion: the companion's instance is used for a field"
  ) {
    val value = YamlUserWithCompanionEmail("Ann", YamlCompanionEmail("a@b.c"))
    YamlDecoder.decode[YamlUserWithCompanionEmail](YamlEncoder.encode(value)) ==> Right(value)
  }

  test("a private[pkg] constructor, derived inside the package") {
    val value = new YamlPackageEmail("a@b.c")
    YamlDecoder.decode[YamlPackageEmail](YamlEncoder.encode(value)) ==> Right(value)
  }
}
