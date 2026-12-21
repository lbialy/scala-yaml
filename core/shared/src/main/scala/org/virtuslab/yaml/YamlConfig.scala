// Ported from kubuszok/kindlings: yaml-derivation/src/main/scala/hearth/kindlings/yamlderivation/YamlConfig.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
// Modified for scala-yaml: package names, Scala 3.3 / released-API adjustments.
package org.virtuslab.yaml

/** Derivation configuration.
  *
  * The defaults match scala-yaml's own derivation (`derives YamlCodec`): constructor defaults fill in absent fields,
  * and the subtypes of sealed traits / enums are written without type information and decoded by trying every subtype
  * in turn (the first that decodes wins).
  *
  * @param discriminator
  *   write the subtype's name in this field of its mapping (instead of scala-yaml's untagged encoding)
  * @param enumAsStrings
  *   write the cases of an enum (a Scala 3 `enum` without parameters, a sealed family of case objects, a Java enum, a
  *   `scala.Enumeration`) as their names, and decode them from their names (default: on; [[withoutEnumAsStrings]]
  *   restores the old untagged encoding, which writes every case as `{}` and cannot tell the cases apart)
  * @param useDefaults
  *   use constructor defaults for absent fields (default: on, as scala-yaml; [[withoutUseDefaults]] turns it off)
  * @param wrappedSubtypes
  *   without a discriminator, wrap each subtype in a single-key mapping `{ SubtypeName: ... }` (instead of scala-yaml's
  *   untagged encoding)
  *
  * How decoding failures are reported is set with [[withAccumulatingErrors]] / [[withFailFastErrors]] (see
  * [[accumulatingErrors]]).
  */
final case class YamlConfig(
    transformMemberNames: String => String = identity,
    transformConstructorNames: String => String = identity,
    discriminator: Option[String] = None,
    enumAsStrings: Boolean = true,
    useDefaults: Boolean = true,
    wrappedSubtypes: Boolean = false
) {

  def withTransformMemberNames(f: String => String): YamlConfig = copy(transformMemberNames = f)
  def withTransformConstructorNames(f: String => String): YamlConfig =
    copy(transformConstructorNames = f)
  def withSnakeCaseMemberNames: YamlConfig  = copy(transformMemberNames = YamlConfig.snakeCase)
  def withKebabCaseMemberNames: YamlConfig  = copy(transformMemberNames = YamlConfig.kebabCase)
  def withPascalCaseMemberNames: YamlConfig = copy(transformMemberNames = YamlConfig.pascalCase)
  def withScreamingSnakeCaseMemberNames: YamlConfig =
    copy(transformMemberNames = YamlConfig.screamingSnakeCase)
  def withSnakeCaseConstructorNames: YamlConfig =
    copy(transformConstructorNames = YamlConfig.snakeCase)
  def withKebabCaseConstructorNames: YamlConfig =
    copy(transformConstructorNames = YamlConfig.kebabCase)
  def withDiscriminator(field: String): YamlConfig = copy(discriminator = Some(field))
  def withEnumAsStrings: YamlConfig                = copy(enumAsStrings = true)

  /** Write enum cases like other sum subtypes (untagged: every case object becomes `{}`). */
  def withoutEnumAsStrings: YamlConfig = copy(enumAsStrings = false)

  /** Use constructor defaults for absent fields (the default, as scala-yaml). */
  def withUseDefaults: YamlConfig = copy(useDefaults = true)

  /** Absent fields fail even when they have a constructor default. */
  def withoutUseDefaults: YamlConfig = copy(useDefaults = false)

  /** Without a discriminator, wrap each subtype in a single-key mapping `{ SubtypeName: ... }` .
    */
  def withWrappedSubtypes: YamlConfig = copy(wrappedSubtypes = true)

  /** Without a discriminator, write subtypes untagged and decode by trying each subtype (the default, as scala-yaml).
    */
  def withUntaggedSubtypes: YamlConfig = copy(wrappedSubtypes = false)

  // Not a constructor parameter: adding one would change the binary signatures (`apply`, `copy`, `unapply`) that code
  // compiled against earlier versions links to (the same approach as `AvroConfig.roundingMode`).
  private var accumulateErrors: Boolean = false

  /** How the derived decoders report failures.
    *
    *   - `false` (the default, as scala-yaml): fail fast - decoding stops at the first failure (in field order) and
    *     returns it as it is; the later fields are not decoded.
    *   - `true` ([[withAccumulatingErrors]]): every field is decoded (recursively: nested case classes, the items of
    *     collections, the values and keys of maps) and the result is ONE `ConstructError` listing every failure with
    *     its path (e.g. `.address.zip`, `.items[2]`); [[YamlDecodingFailures.of]] gives the individual failures.
    */
  def accumulatingErrors: Boolean = accumulateErrors

  /** Decode every field and report all the failures in one `ConstructError`, each with its path (see
    * [[accumulatingErrors]]).
    */
  def withAccumulatingErrors: YamlConfig = {
    val updated = copy()
    updated.accumulateErrors = true
    updated
  }

  /** Stop decoding at the first failure and report only it (the default, as scala-yaml). */
  def withFailFastErrors: YamlConfig = {
    val updated = copy()
    updated.accumulateErrors = false
    updated
  }

  def copy(
      transformMemberNames: String => String = this.transformMemberNames,
      transformConstructorNames: String => String = this.transformConstructorNames,
      discriminator: Option[String] = this.discriminator,
      enumAsStrings: Boolean = this.enumAsStrings,
      useDefaults: Boolean = this.useDefaults,
      wrappedSubtypes: Boolean = this.wrappedSubtypes
  ): YamlConfig = {
    val updated = new YamlConfig(
      transformMemberNames,
      transformConstructorNames,
      discriminator,
      enumAsStrings,
      useDefaults,
      wrappedSubtypes
    )
    updated.accumulateErrors = accumulateErrors
    updated
  }

  override def equals(other: Any): Boolean = other match {
    case that: YamlConfig =>
      transformMemberNames == that.transformMemberNames &&
      transformConstructorNames == that.transformConstructorNames && discriminator == that.discriminator &&
      enumAsStrings == that.enumAsStrings && useDefaults == that.useDefaults &&
      wrappedSubtypes == that.wrappedSubtypes &&
      accumulateErrors == that.accumulateErrors
    case _ => false
  }
  override def hashCode: Int = (
    transformMemberNames,
    transformConstructorNames,
    discriminator,
    enumAsStrings,
    useDefaults,
    wrappedSubtypes,
    accumulateErrors
  ).hashCode
  override def toString: String = {
    val fields = scala.runtime.ScalaRunTime._toString(this)
    if (!accumulateErrors) fields
    else s"${fields.dropRight(1)},accumulatingErrors=true)"
  }
}
object YamlConfig {

  implicit val default: YamlConfig = YamlConfig()

  private[yaml] val snakeCase: String => String = { s =>
    val sb = new StringBuilder
    var i  = 0
    while (i < s.length) {
      val c = s.charAt(i)
      if (c.isUpper) {
        if (i > 0) sb.append('_')
        sb.append(c.toLower)
      } else sb.append(c)
      i += 1
    }
    sb.toString
  }

  private[yaml] val kebabCase: String => String = { s =>
    val sb = new StringBuilder
    var i  = 0
    while (i < s.length) {
      val c = s.charAt(i)
      if (c.isUpper) {
        if (i > 0) sb.append('-')
        sb.append(c.toLower)
      } else sb.append(c)
      i += 1
    }
    sb.toString
  }

  private[yaml] val pascalCase: String => String = { s =>
    if (s.isEmpty) s
    else s.charAt(0).toUpper.toString + s.substring(1)
  }

  private[yaml] val screamingSnakeCase: String => String = { s =>
    val sb = new StringBuilder
    var i  = 0
    while (i < s.length) {
      val c = s.charAt(i)
      if (c.isUpper) {
        if (i > 0) sb.append('_')
        sb.append(c)
      } else sb.append(c.toUpper)
      i += 1
    }
    sb.toString
  }
}
