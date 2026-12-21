# Derivation, configuration and Scala 2.13

Codecs are derived at compile time by macros built on [Hearth](https://github.com/kubuszok/hearth) (the derivation is
ported from [Kindlings](https://github.com/kubuszok/kindlings)). It works on Scala 3 (JVM, JS, Native) and, new, on
Scala 2.13.

## Scala 3

`derives YamlCodec`, `YamlEncoder.derived[T]`, `YamlDecoder.derived[T]`, `deriveYamlCodec[T]` and friends work as
before, with one change: **enums are written as their names**. A Scala 3 `enum` without parameters, a sealed family of
case objects, a Java enum or a `scala.Enumeration` value is written as `North` and read back from `North`. Before, every
case was written as `{}` and read back as the first case, so the value was lost. `YamlConfig.default.withoutEnumAsStrings`
restores the old encoding.

## Scala 2.13

Scala 2.13 has no `derives`, so derive the instances in the companion object:

```scala
import org.virtuslab.yaml._

case class Address(city: String, zipcode: String)
object Address {
  implicit val codec: YamlCodec[Address] = YamlCodec.derived[Address]
}

case class Person(name: String, age: Int, address: Address, nickname: Option[String] = None)
object Person {
  implicit val codec: YamlCodec[Person] = YamlCodec.derived[Person]
}

val person = "name: John\nage: 30\naddress:\n  city: Ełk\n  zipcode: 19-300".as[Person]
// Right(Person(John,30,Address(Ełk,19-300),None))
```

`YamlEncoder.derived` and `YamlDecoder.derived` derive just one direction. The semantics are those of Scala 3:

- fields are keyed by their Scala names; absent fields take the constructor default; `Option` fields may be absent;
- enums (see above) are written as their names;
- other sealed traits are written untagged (the subtype as it is) and read by trying the subtypes one after another, the first
  that decodes wins. On Scala 3 they are tried in declaration order. On Scala 2.13 the declaration order of a sealed
  type compiled elsewhere is not known to macros, so the subtypes are tried **in the alphabetical order of their
  names**; use a discriminator (below) when subtypes overlap.

## Other types

`YamlEncoder.derive[T]`, `YamlDecoder.derive[T]` and `YamlCodec.derive[T]` also derive instances for what has no `Mirror`
on Scala 3 (opaque types, value classes, `Array`, `IArray`, Java enums, ...). `YamlEncoder.encode(value)`,
`YamlEncoder.toYamlString(value)`, `YamlDecoder.decode[T](node)` and `YamlDecoder.fromYamlString[T](yaml)` derive and
use an instance in place, and `import org.virtuslab.yaml.syntax.*` adds `value.toYamlString` and
`yaml.fromYamlString[T]`.

## Configuration

Everything below is opt-in: the default `YamlConfig` reproduces the behaviour described above. Put a `YamlConfig` in
implicit scope where the instance is derived:

```scala
import org.virtuslab.yaml._
import org.virtuslab.yaml.annotations.{fieldName, transientField}

sealed trait Shape
case class Circle(radius: Double) extends Shape
case class Rectangle(width: Double, height: Double) extends Shape

case class Server(@fieldName("host-name") hostName: String, maxConnections: Int, @transientField cache: Int = 0)

object Config {
  implicit val config: YamlConfig = YamlConfig.default
    .withSnakeCaseMemberNames // maxConnections -> max_connections
    .withDiscriminator("type") // { type: Circle, radius: 1.0 } instead of untagged subtypes

  implicit val shape: YamlCodec[Shape]   = YamlCodec.derived[Shape]
  implicit val server: YamlCodec[Server] = YamlCodec.derived[Server]
}
```

- `withTransformMemberNames`, `withSnakeCaseMemberNames`, `withKebabCaseMemberNames`, `withPascalCaseMemberNames`,
  `withScreamingSnakeCaseMemberNames`: field names;
- `withTransformConstructorNames`, `withSnakeCaseConstructorNames`, `withKebabCaseConstructorNames`: subtype names;
- `withDiscriminator(field)`, `withWrappedSubtypes` (`{ Circle: { radius: 1.0 } }`), `withoutEnumAsStrings` (enum cases
  written as `{}`, as in 0.3.x);
- `withoutUseDefaults`: absent fields fail even when they have a default;
- `withAccumulatingErrors` / `withFailFastErrors`: decoding reports every failing field, or the first one;
- `@fieldName("name")` renames a field, `@transientField` leaves a field out (it needs a default to be decoded).

Map keys are written and read with a `YamlKeyEncoder[K]` / `YamlKeyDecoder[K]`; the built-in ones cover common key types
(strings, numbers, enums, value classes, ...), and you can provide your own.

## What the user has to know

The macros are executed by the Scala compiler, so [Hearth](https://github.com/kubuszok/hearth) (`hearth`,
`hearth-micro-fp`, `hearth-better-printers`) is on the compile classpath of the projects using scala-yaml. The generated
code only uses scala-yaml's runtime classes. On Scala.js, Hearth's artifacts are compiled with Scala.js 1.23, so the
Scala.js sbt plugin has to be 1.23 or newer (`addSbtPlugin("org.scala-js" % "sbt-scalajs" % "1.23.0")` in `project/plugins.sbt`).
