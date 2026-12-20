// Ported from kubuszok/kindlings: yaml-derivation/src/test/scala/hearth/kindlings/yamlderivation/InlineMethodsSpec.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml
package derivation

import hearth.MacroSuite

class NotAYamlType

final class InlineMethodsSpec extends MacroSuite {

  group("YamlEncoder.toYamlString") {

    test("simple case class") {
      val yaml = YamlEncoder.toYamlString(SimplePerson("Alice", 30))
      yaml.contains("Alice") ==> true
      yaml.contains("30") ==> true
    }

    test("with custom config") {
      implicit val config: YamlConfig = YamlConfig.default.withSnakeCaseMemberNames
      val yaml                        = YamlEncoder.toYamlString(CamelCasePerson("Alice", "Smith"))
      yaml.contains("first_name") ==> true
      yaml.contains("last_name") ==> true
    }

    // the derived body is spliced as a local val's right-hand side: before Hearth 90383964 Scala 3 -Xcheck-macros
    // rejected the Option lambda it creates ("Block contains definition with different owners")
    test("recursive type reached through an Option") {
      val value = RecursiveOption("a", Some(RecursiveOption("b", None)))
      val yaml  = YamlEncoder.toYamlString(value)
      YamlDecoder.fromYamlString[RecursiveOption](yaml) ==> Right(value)
    }
  }

  group("YamlDecoder.fromYamlString") {

    test("simple case class success") {
      val yaml   = "name: Alice\nage: 30\n"
      val result = YamlDecoder.fromYamlString[SimplePerson](yaml)
      result ==> Right(SimplePerson("Alice", 30))
    }

    test("invalid YAML returns Left") {
      val result = YamlDecoder.fromYamlString[SimplePerson]("not: [valid: yaml: {")
      result.isLeft ==> true
    }
  }

  group("toYamlString of empty collections") {

    val empties = WithEmpties(Nil, Map.empty, List(Nil, List(1)), Map("k" -> Nil), "x")
    val lines   = (yaml: String) => yaml.linesIterator.map(_.trim).toSet

    // (kindlings, on the scala-yaml 0.3.x printer, printed an empty value by default; the printer of `main` writes
    // `[]` and `{}` itself, so the default is what `withEmptyCollectionsAsFlow` asked for there)
    test("default: printed as [] and {}, as scala-yaml (and decodes back)") {
      val yaml = YamlEncoder.toYamlString(empties)
      assert(lines(yaml).contains("list: []"), yaml)
      assert(lines(yaml).contains("map: {}"), yaml)
      YamlDecoder.fromYamlString[WithEmpties](yaml) ==> Right(empties)
    }

    test("withEmptyCollectionsAsFlow: printed as [] and {} (also nested) and decodes back") {
      implicit val config: YamlConfig = YamlConfig.default.withEmptyCollectionsAsFlow
      val yaml                        = YamlEncoder.toYamlString(empties)
      val printed                     = lines(yaml)
      assert(printed.contains("list: []"), yaml)
      assert(printed.contains("map: {}"), yaml)
      assert(printed.contains("- []"), yaml)  // the empty list nested in `nested`
      assert(printed.contains("k: []"), yaml) // the empty list nested in `mapOfLists`
      YamlDecoder.fromYamlString[WithEmpties](yaml) ==> Right(empties)
    }

    test("withEmptyCollectionsAsFlow: a top-level empty collection and non-empty ones") {
      implicit val config: YamlConfig = YamlConfig.default.withEmptyCollectionsAsFlow
      YamlEncoder.toYamlString(List.empty[Int]).trim ==> "[]"
      YamlEncoder.toYamlString(Map.empty[String, Int]).trim ==> "{}"
      val full = WithEmpties(List(1), Map("a" -> 1), List(List(2)), Map("k" -> List(3)), "x")
      YamlDecoder.fromYamlString[WithEmpties](YamlEncoder.toYamlString(full)) ==> Right(full)
    }

    test("withoutEmptyCollectionsAsFlow restores the default") {
      implicit val config: YamlConfig =
        YamlConfig.default.withEmptyCollectionsAsFlow.withoutEmptyCollectionsAsFlow
      config.emptyCollectionsAsFlow ==> false
      YamlEncoder.toYamlString(empties) ==> YamlEncoder.toYamlString(empties)(using
        YamlConfig.default
      )
    }

    test("syntax.toYamlString honours withEmptyCollectionsAsFlow") {
      import syntax.*
      implicit val config: YamlConfig = YamlConfig.default.withEmptyCollectionsAsFlow
      YamlDecoder.fromYamlString[WithEmpties](empties.toYamlString) ==> Right(empties)
    }
  }

  group("syntax.toYamlString") {

    test("simple case class") {
      import syntax.*
      val yaml = SimplePerson("Alice", 30).toYamlString
      yaml.contains("Alice") ==> true
      yaml.contains("30") ==> true
    }

    test("recursive type reached through an Option") {
      import syntax.*
      val value = RecursiveOption("a", Some(RecursiveOption("b", None)))
      YamlDecoder.fromYamlString[RecursiveOption](value.toYamlString) ==> Right(value)
    }

    test("with custom config") {
      import syntax.*
      implicit val config: YamlConfig = YamlConfig.default.withSnakeCaseMemberNames
      val yaml                        = CamelCasePerson("Alice", "Smith").toYamlString
      yaml.contains("first_name") ==> true
      yaml.contains("last_name") ==> true
    }
  }

  group("syntax.fromYamlString") {

    test("simple case class success") {
      import syntax.*
      val result = "name: Alice\nage: 30\n".fromYamlString[SimplePerson]
      result ==> Right(SimplePerson("Alice", 30))
    }

    test("invalid YAML returns Left") {
      import syntax.*
      val result = "not: [valid: yaml: {".fromYamlString[SimplePerson]
      result.isLeft ==> true
    }
  }

  group("round-trip") {

    test("toYamlString then fromYamlString") {
      val value  = SimplePerson("Bob", 25)
      val yaml   = YamlEncoder.toYamlString(value)
      val result = YamlDecoder.fromYamlString[SimplePerson](yaml)
      result ==> Right(value)
    }

    test("syntax toYamlString then fromYamlString") {
      import syntax.*
      val value  = SimplePerson("Bob", 25)
      val yaml   = value.toYamlString
      val result = yaml.fromYamlString[SimplePerson]
      result ==> Right(value)
    }
  }

  group("compile-time errors") {

    test("encode with unhandled type produces error message") {
      compileErrors(
        """
        import org.virtuslab.yaml.YamlEncoder; import org.virtuslab.yaml.derivation.NotAYamlType
        YamlEncoder.encode(new NotAYamlType)
        """
      ).check(
        "Macro derivation failed with the following errors:",
        "  - The type org.virtuslab.yaml.derivation.NotAYamlType was not handled by any encoder derivation rule:",
        "Enable debug logging with: import org.virtuslab.yaml.debug.logDerivationForYamlEncoder or scalac option -Xmacro-settings:yamlDerivation.logDerivation=true"
      )
    }

    test("fromYamlString with unhandled type produces error message") {
      compileErrors(
        """
        import org.virtuslab.yaml.YamlDecoder; import org.virtuslab.yaml.derivation.NotAYamlType
        YamlDecoder.fromYamlString[NotAYamlType]("foo: bar")
        """
      ).check(
        "Macro derivation failed with the following errors:",
        "  - The type org.virtuslab.yaml.derivation.NotAYamlType was not handled by any decoder derivation rule:",
        "Enable debug logging with: import org.virtuslab.yaml.debug.logDerivationForYamlDecoder or scalac option -Xmacro-settings:yamlDerivation.logDerivation=true"
      )
    }

    test("fromYamlString with Nothing type parameter produces clear error") {
      compileErrors(
        """
        import org.virtuslab.yaml.YamlDecoder
        val result = YamlDecoder.fromYamlString("foo: bar")
        """
      ).check(
        "type parameter was inferred as"
      )
    }
  }
}
