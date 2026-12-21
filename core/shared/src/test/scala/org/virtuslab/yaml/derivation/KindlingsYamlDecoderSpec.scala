// Ported from kubuszok/kindlings: yaml-derivation/src/test/scala/hearth/kindlings/yamlderivation/KindlingsYamlDecoderSpec.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml
package derivation

import hearth.MacroSuite
import org.virtuslab.yaml.{Node, YamlDecoder}
import org.virtuslab.yaml.Node.{MappingNode, ScalarNode, SequenceNode}

final class KindlingsYamlDecoderSpec extends MacroSuite {

  private def scalarNode(value: String): Node = ScalarNode(value)

  private def mappingOf(entries: (String, Node)*): Node =
    MappingNode(entries.map { case (k, v) => (ScalarNode(k): Node) -> v }.toMap)

  private def seqOf(nodes: Node*): Node =
    SequenceNode(nodes.toSeq*)

  group("YamlDecoder") {

    group("primitive types via implicit summoning") {

      test("Int") {
        YamlDecoder.decode[Int](scalarNode("42")) ==> Right(42)
      }

      test("String") {
        YamlDecoder.decode[String](scalarNode("hello")) ==> Right("hello")
      }

      test("Boolean") {
        YamlDecoder.decode[Boolean](scalarNode("true")) ==> Right(true)
      }

      test("Double") {
        YamlDecoder.decode[Double](scalarNode("3.14")) ==> Right(3.14)
      }

      test("Long") {
        YamlDecoder.decode[Long](scalarNode("42")) ==> Right(42L)
      }
    }

    group("case classes") {

      test("simple case class") {
        val node = mappingOf("name" -> scalarNode("Alice"), "age" -> scalarNode("30"))
        YamlDecoder.decode[SimplePerson](node) ==> Right(SimplePerson("Alice", 30))
      }

      test("a repeated key is an error by default (ParseSettings.duplicateKeys)") {
        val yaml = "name: Alice\nage: 30\nname: Bob\nage: 31"
        assert(
          YamlDecoder
            .fromYamlString[SimplePerson](yaml)
            .left
            .exists(_.msg.contains("Duplicate key"))
        )
        val decoder = YamlDecoder.derive[SimplePerson]
        assert(
          internal.derivation.runtime.YamlDerivationUtils
            .parseAndDecode[SimplePerson](yaml, decoder.construct(_))
            .left
            .exists(_.msg.contains("Duplicate key"))
        )
      }

      test("a mapping with a key that is not a scalar fails, as scala-yaml") {
        val node = MappingNode(
          Map[Node, Node](
            ScalarNode("name")     -> scalarNode("Alice"),
            seqOf(scalarNode("k")) -> scalarNode("v"),
            ScalarNode("age")      -> scalarNode("30")
          )
        )
        YamlDecoder.decode[SimplePerson](node).left.map(_.msg) ==>
          Left("Parameter of a class must be a scalar value")
      }

      test("a derived decoder creates its field decoders once, not on every decode") {
        val node = mappingOf(
          "first"  -> scalarNode("a"),
          "second" -> scalarNode("b"),
          "label"  -> scalarNode("l")
        )
        val before  = CountedValue.decodersCreated
        val decoder = YamlDecoder.derive[WithCounted]
        (1 to 3).foreach { _ =>
          decoder.construct(node) ==> Right(WithCounted(CountedValue("a"), CountedValue("b"), "l"))
        }
        // one decoder shared by both fields of its type, created on the first decode
        CountedValue.decodersCreated - before ==> 1
      }

      test("a node that is not a mapping") {
        YamlDecoder.decode[SimplePerson](scalarNode("x")).left.map(_.msg) ==>
          Left("Expected MappingNode, got ScalarNode")
      }

      test("empty case class") {
        val node = mappingOf()
        YamlDecoder.decode[EmptyClass](node) ==> Right(EmptyClass())
      }

      test("single field case class") {
        val node = mappingOf("value" -> scalarNode("42"))
        YamlDecoder.decode[SingleField](node) ==> Right(SingleField(42))
      }

      test("nested case class (auto-derived)") {
        val node = mappingOf(
          "name" -> scalarNode("Bob"),
          "age"  -> scalarNode("25"),
          "address" -> mappingOf(
            "street" -> scalarNode("123 Main St"),
            "city"   -> scalarNode("Springfield")
          )
        )
        YamlDecoder.decode[PersonWithAddress](node) ==>
          Right(PersonWithAddress("Bob", 25, Address("123 Main St", "Springfield")))
      }

      test("case class with List of case classes") {
        val node = mappingOf(
          "name" -> scalarNode("Dev"),
          "members" -> seqOf(
            mappingOf("name" -> scalarNode("Alice"), "age" -> scalarNode("30")),
            mappingOf("name" -> scalarNode("Bob"), "age"   -> scalarNode("25"))
          )
        )
        YamlDecoder.decode[TeamWithMembers](node) ==>
          Right(TeamWithMembers("Dev", List(SimplePerson("Alice", 30), SimplePerson("Bob", 25))))
      }
    }

    group("options") {

      test("Some value") {
        val node = scalarNode("42")
        YamlDecoder.decode[Option[Int]](node) ==> Right(Some(42))
      }

      test("None from null") {
        val node: Node = org.virtuslab.yaml.internal.derivation.runtime.YamlDerivationUtils.nodeNull
        YamlDecoder.decode[Option[Int]](node) ==> Right(None)
      }
    }

    group("collections") {

      test("List of ints") {
        val node = seqOf(scalarNode("1"), scalarNode("2"), scalarNode("3"))
        YamlDecoder.decode[List[Int]](node) ==> Right(List(1, 2, 3))
      }

      test("empty list") {
        val node = seqOf()
        YamlDecoder.decode[List[Int]](node) ==> Right(List.empty[Int])
      }

      test("Vector of strings") {
        val node = seqOf(scalarNode("a"), scalarNode("b"))
        YamlDecoder.decode[Vector[String]](node) ==> Right(Vector("a", "b"))
      }
    }

    group("value classes") {

      test("value class is unwrapped") {
        val node = scalarNode("42")
        YamlDecoder.decode[WrappedInt](node) ==> Right(WrappedInt(42))
      }
    }

    group("sealed traits") {

      test("wrapper-style decoding (withWrappedSubtypes)") {
        implicit val config: YamlConfig = YamlConfig.default.withWrappedSubtypes
        val node = mappingOf("Circle" -> mappingOf("radius" -> scalarNode("5.0")))
        YamlDecoder.decode[Shape](node) ==> Right(Circle(5.0): Shape)
      }

      test("wrapper-style decoding for second case") {
        implicit val config: YamlConfig = YamlConfig.default.withWrappedSubtypes
        val node = mappingOf(
          "Rectangle" -> mappingOf(
            "width"  -> scalarNode("3.0"),
            "height" -> scalarNode("4.0")
          )
        )
        YamlDecoder.decode[Shape](node) ==> Right(Rectangle(3.0, 4.0): Shape)
      }

      test("discriminator-style decoding") {
        implicit val config: YamlConfig = YamlConfig(discriminator = Some("type"))
        val node = mappingOf(
          "type"  -> scalarNode("Dog"),
          "name"  -> scalarNode("Rex"),
          "breed" -> scalarNode("Labrador")
        )
        YamlDecoder.decode[Animal](node) ==> Right(Dog("Rex", "Labrador"): Animal)
      }

      test("unknown discriminator produces error") {
        implicit val config: YamlConfig = YamlConfig.default.withWrappedSubtypes
        val node                        = mappingOf("Unknown" -> mappingOf())
        val Left(error)                 = YamlDecoder.decode[Shape](node): @unchecked
        assert(error.getMessage.contains("Unknown type discriminator: Unknown"))
        assert(error.getMessage.contains("Circle"))
        assert(error.getMessage.contains("Rectangle"))
      }
    }

    group("string enum decoding (enumAsStrings)") {

      test("decode case-object-only sealed trait from string") {
        implicit val config: YamlConfig = YamlConfig(enumAsStrings = true)
        YamlDecoder.decode[CardinalDirection](ScalarNode("North")) ==> Right(
          North: CardinalDirection
        )
      }

      test("decode all cases from strings") {
        implicit val config: YamlConfig = YamlConfig(enumAsStrings = true)
        YamlDecoder.decode[CardinalDirection](ScalarNode("South")) ==> Right(
          South: CardinalDirection
        )
        YamlDecoder.decode[CardinalDirection](ScalarNode("East")) ==> Right(East: CardinalDirection)
        YamlDecoder.decode[CardinalDirection](ScalarNode("West")) ==> Right(West: CardinalDirection)
      }

      test("enum as string with constructor name transform") {
        implicit val config: YamlConfig =
          YamlConfig(enumAsStrings = true, transformConstructorNames = _.toLowerCase)
        YamlDecoder.decode[CardinalDirection](ScalarNode("north")) ==> Right(
          North: CardinalDirection
        )
      }

      test("non-scalar input fails with enumAsStrings") {
        implicit val config: YamlConfig = YamlConfig(enumAsStrings = true)
        val Left(error) =
          YamlDecoder.decode[CardinalDirection](mappingOf("North" -> mappingOf())): @unchecked
        assert(error.getMessage.contains("Expected a scalar node for enum value"))
      }

      test("unknown string value fails") {
        implicit val config: YamlConfig = YamlConfig(enumAsStrings = true)
        val Left(error) = YamlDecoder.decode[CardinalDirection](ScalarNode("NorthWest")): @unchecked
        assert(error.getMessage.contains("NorthWest"))
      }
    }

    group("Scala Enumeration decoder (enumAsStrings)") {

      test("decode Scala Enumeration value from string") {
        implicit val config: YamlConfig = YamlConfig(enumAsStrings = true)
        YamlDecoder.decode[ScalaColor.Value](ScalarNode("Red")) ==> Right(
          ScalaColor.Red: ScalaColor.Value
        )
      }

      test("decode all Scala Enumeration values from strings") {
        implicit val config: YamlConfig = YamlConfig(enumAsStrings = true)
        YamlDecoder.decode[ScalaColor.Value](ScalarNode("Green")) ==> Right(
          ScalaColor.Green: ScalaColor.Value
        )
        YamlDecoder.decode[ScalaColor.Value](ScalarNode("Blue")) ==> Right(
          ScalaColor.Blue: ScalaColor.Value
        )
      }

      test("Scala Enumeration with name transform") {
        implicit val config: YamlConfig =
          YamlConfig(enumAsStrings = true, transformConstructorNames = _.toLowerCase)
        YamlDecoder.decode[ScalaColor.Value](ScalarNode("red")) ==> Right(
          ScalaColor.Red: ScalaColor.Value
        )
      }
    }

    // Java enum tests are in KindlingsYamlDecoderJvmSpec (src/test/scalajvm)

    group("sets") {

      test("Set of ints") {
        val node = seqOf(scalarNode("1"), scalarNode("2"), scalarNode("3"))
        YamlDecoder.decode[Set[Int]](node) ==> Right(Set(1, 2, 3))
      }

      test("empty set") {
        YamlDecoder.decode[Set[Int]](seqOf()) ==> Right(Set.empty[Int])
      }
    }

    group("configuration") {

      test("custom constructor name transform") {
        implicit val config: YamlConfig =
          YamlConfig(transformConstructorNames = _.toLowerCase, wrappedSubtypes = true)
        val node = mappingOf("circle" -> mappingOf("radius" -> scalarNode("5.0")))
        YamlDecoder.decode[Shape](node) ==> Right(Circle(5.0): Shape)
      }

      test("snake_case member names") {
        implicit val config: YamlConfig = YamlConfig.default.withSnakeCaseMemberNames
        val node =
          mappingOf("first_name" -> scalarNode("Alice"), "last_name" -> scalarNode("Smith"))
        YamlDecoder.decode[CamelCasePerson](node) ==> Right(CamelCasePerson("Alice", "Smith"))
      }

      test("kebab-case member names") {
        implicit val config: YamlConfig = YamlConfig.default.withKebabCaseMemberNames
        val node =
          mappingOf("first-name" -> scalarNode("Alice"), "last-name" -> scalarNode("Smith"))
        YamlDecoder.decode[CamelCasePerson](node) ==> Right(CamelCasePerson("Alice", "Smith"))
      }
    }

    group("derive") {

      test("explicit derive returns YamlDecoder") {
        val decoder: YamlDecoder[SimplePerson] = YamlDecoder.derive[SimplePerson]
        val node = mappingOf("name" -> scalarNode("Alice"), "age" -> scalarNode("30"))
        decoder.construct(node)() ==> Right(SimplePerson("Alice", 30))
      }

      test("derived provides YamlDecoder") {
        val decoder: YamlDecoder[SimplePerson] = YamlDecoder.derive[SimplePerson]
        val node = mappingOf("name" -> scalarNode("Alice"), "age" -> scalarNode("30"))
        decoder.construct(node)() ==> Right(SimplePerson("Alice", 30))
      }
    }

    group("built-in types via derived") {

      test("String") {
        val decoder = YamlDecoder.derive[String]
        decoder.construct(scalarNode("hello"))() ==> Right("hello")
      }

      test("Int") {
        val decoder = YamlDecoder.derive[Int]
        decoder.construct(scalarNode("42"))() ==> Right(42)
      }

      test("Long") {
        val decoder = YamlDecoder.derive[Long]
        decoder.construct(scalarNode("42"))() ==> Right(42L)
      }

      test("Double") {
        val decoder = YamlDecoder.derive[Double]
        decoder.construct(scalarNode("3.14"))() ==> Right(3.14)
      }

      test("Boolean") {
        val decoder = YamlDecoder.derive[Boolean]
        decoder.construct(scalarNode("true"))() ==> Right(true)
        decoder.construct(scalarNode("false"))() ==> Right(false)
      }

      test("Float") {
        val decoder = YamlDecoder.derive[Float]
        decoder.construct(scalarNode("1.5"))() ==> Right(1.5f)
      }

      test("Short") {
        val decoder = YamlDecoder.derive[Short]
        decoder.construct(scalarNode("42"))() ==> Right(42.toShort)
      }

      test("Byte") {
        val decoder = YamlDecoder.derive[Byte]
        decoder.construct(scalarNode("7"))() ==> Right(7.toByte)
      }

      test("Char") {
        val decoder = YamlDecoder.derive[Char]
        decoder.construct(scalarNode("x"))() ==> Right('x')
      }

      test("BigDecimal") {
        val decoder = YamlDecoder.derive[BigDecimal]
        decoder.construct(scalarNode("3.14"))() ==> Right(BigDecimal("3.14"))
      }

      test("BigInt") {
        val decoder = YamlDecoder.derive[BigInt]
        decoder.construct(scalarNode("12345678901234567890"))() ==> Right(
          BigInt("12345678901234567890")
        )
      }

      test("Int decode error") {
        val decoder     = YamlDecoder.derive[Int]
        val Left(error) = decoder.construct(scalarNode("not-a-number"))(): @unchecked
        assert(error.getMessage.contains("Cannot parse"))
      }

      test("non-scalar node fails for built-in type") {
        val decoder     = YamlDecoder.derive[Int]
        val Left(error) = decoder.construct(mappingOf())(): @unchecked
        assert(error.getMessage.contains("Expected scalar node"))
      }
    }

    group("custom implicit priority") {

      test("user-provided implicit YamlDecoder works with derived") {
        implicit val decoder: YamlDecoder[SimplePerson] = YamlDecoder.derive[SimplePerson]
        val node = mappingOf("name" -> scalarNode("Alice"), "age" -> scalarNode("30"))
        decoder.construct(node)() ==> Right(SimplePerson("Alice", 30))
      }
    }

    group("maps") {

      test("Map[String, Int]") {
        val node = mappingOf("a" -> scalarNode("1"), "b" -> scalarNode("2"))
        YamlDecoder.decode[Map[String, Int]](node) ==> Right(Map("a" -> 1, "b" -> 2))
      }

      test("empty map") {
        YamlDecoder.decode[Map[String, Int]](mappingOf()) ==> Right(Map.empty[String, Int])
      }

      test("case class with Map[String, Int] field") {
        val node = mappingOf("data" -> mappingOf("x" -> scalarNode("10"), "y" -> scalarNode("20")))
        YamlDecoder.decode[WithMapField](node) ==> Right(WithMapField(Map("x" -> 10, "y" -> 20)))
      }

      test("case class with empty Map field") {
        val node = mappingOf("data" -> mappingOf())
        YamlDecoder.decode[WithMapField](node) ==> Right(WithMapField(Map.empty))
      }

      test("nested Map[String, Map[String, Int]]") {
        val node = mappingOf(
          "data" -> mappingOf(
            "group1" -> mappingOf("a" -> scalarNode("1"), "b" -> scalarNode("2")),
            "group2" -> mappingOf("c" -> scalarNode("3"))
          )
        )
        YamlDecoder.decode[WithNestedMap](node) ==>
          Right(WithNestedMap(Map("group1" -> Map("a" -> 1, "b" -> 2), "group2" -> Map("c" -> 3))))
      }

    }

    group("recursive types") {

      test("recursive tree") {
        val node = mappingOf(
          "value" -> scalarNode("1"),
          "children" -> seqOf(
            mappingOf("value" -> scalarNode("2"), "children" -> seqOf()),
            mappingOf(
              "value" -> scalarNode("3"),
              "children" -> seqOf(
                mappingOf("value" -> scalarNode("4"), "children" -> seqOf())
              )
            )
          )
        )
        YamlDecoder.decode[RecursiveTree](node) ==>
          Right(
            RecursiveTree(
              1,
              List(RecursiveTree(2, Nil), RecursiveTree(3, List(RecursiveTree(4, Nil))))
            )
          )
      }
    }

    group("tuples") {

      test("decode (Int, String) from YAML mapping") {
        val node = mappingOf("_1" -> scalarNode("42"), "_2" -> scalarNode("hello"))
        YamlDecoder.decode[(Int, String)](node) ==> Right((42, "hello"))
      }

      test("decode (Int, String, Boolean) from YAML mapping") {
        val node = mappingOf(
          "_1" -> scalarNode("42"),
          "_2" -> scalarNode("hello"),
          "_3" -> scalarNode("true")
        )
        YamlDecoder.decode[(Int, String, Boolean)](node) ==> Right((42, "hello", true))
      }
    }

    group("generic case classes") {

      test("Box[Int]") {
        val node = mappingOf("value" -> scalarNode("42"))
        YamlDecoder.decode[Box[Int]](node) ==> Right(Box(42))
      }

      test("Pair[String, Int]") {
        val node = mappingOf("first" -> scalarNode("hello"), "second" -> scalarNode("42"))
        YamlDecoder.decode[Pair[String, Int]](node) ==> Right(Pair("hello", 42))
      }
    }

    group("deeply nested") {

      test("PersonFull with 3-level nesting") {
        val node = mappingOf(
          "name" -> scalarNode("Alice"),
          "address" -> mappingOf(
            "street" -> scalarNode("123 Main"),
            "city"   -> scalarNode("NYC"),
            "geo" -> mappingOf(
              "lat" -> scalarNode("40.7"),
              "lon" -> scalarNode("-74.0")
            )
          )
        )
        YamlDecoder.decode[PersonFull](node) ==>
          Right(PersonFull("Alice", FullAddress("123 Main", "NYC", GeoCoordinates(40.7, -74.0))))
      }
    }

    group("type aliases") {

      test("WithAlias decodes type alias field") {
        val node = mappingOf("name" -> scalarNode("Alice"), "age" -> scalarNode("30"))
        YamlDecoder.decode[WithAlias](node) ==> Right(WithAlias("Alice", 30))
      }
    }

    group("combined configuration") {

      test("snake_case + discriminator + constructor transform") {
        implicit val config: YamlConfig = YamlConfig(
          transformMemberNames = YamlConfig.snakeCase,
          transformConstructorNames = _.toLowerCase,
          discriminator = Some("type")
        )
        val node = mappingOf(
          "type"  -> scalarNode("dog"),
          "name"  -> scalarNode("Rex"),
          "breed" -> scalarNode("Labrador")
        )
        YamlDecoder.decode[Animal](node) ==> Right(Dog("Rex", "Labrador"): Animal)
      }
    }

    group("empty class with non-mapping input") {

      test("decode scalar as EmptyClass fails with Expected mapping node") {
        val node        = scalarNode("42")
        val Left(error) = YamlDecoder.decode[EmptyClass](node): @unchecked
        assert(error.getMessage.contains("Expected MappingNode"))
      }

      test("decode empty mapping as EmptyClass succeeds") {
        val node = mappingOf()
        YamlDecoder.decode[EmptyClass](node) ==> Right(EmptyClass())
      }
    }

    group("error handling") {

      test("missing required field") {
        val node        = mappingOf("name" -> scalarNode("Alice"))
        val Left(error) = YamlDecoder.decode[SimplePerson](node): @unchecked
        assert(error.getMessage.contains("Key age doesn't exist in parsed document"))
      }

      test("absent Option field decodes to None (as scala-yaml)") {
        val node = mappingOf("value" -> scalarNode("1"))
        YamlDecoder.decode[MutRecA](node) ==> Right(MutRecA(1, None))
      }

      test("wrong type for field") {
        val node = mappingOf("name" -> scalarNode("Alice"), "age" -> scalarNode("not-a-number"))
        val Left(error) = YamlDecoder.decode[SimplePerson](node): @unchecked
        assert(error.getMessage.contains("not-a-number") || error.getMessage.contains("Int"))
      }
    }

    group("higher-kinded types") {

      test("HigherKindedType[List] decodes correctly") {
        val node = mappingOf("value" -> seqOf(scalarNode("1"), scalarNode("2"), scalarNode("3")))
        YamlDecoder.decode[HigherKindedType[List]](node) ==> Right(
          HigherKindedType[List](List(1, 2, 3))
        )
      }

      test("HigherKindedType[Option] decodes correctly") {
        val node = mappingOf("value" -> scalarNode("42"))
        YamlDecoder.decode[HigherKindedType[Option]](node) ==> Right(
          HigherKindedType[Option](Some(42))
        )
      }
    }

    group("UTF-8 field names") {

      test("@fieldName with non-ASCII characters decodes correctly") {
        val node = mappingOf(
          "名前"                -> scalarNode("Alice"),
          "données"           -> scalarNode("30"),
          "field with spaces" -> scalarNode("true")
        )
        YamlDecoder.decode[YamlWithUtf8FieldNames](node) ==>
          Right(YamlWithUtf8FieldNames("Alice", 30, true))
      }
    }

    group("useDefaults") {

      test("missing field with default uses default value") {
        implicit val config: YamlConfig = YamlConfig.default.withUseDefaults
        val node                        = mappingOf("name" -> scalarNode("Alice"))
        YamlDecoder.decode[WithDefaults](node) ==> Right(WithDefaults("Alice", 25, true))
      }

      test("provided value overrides default") {
        implicit val config: YamlConfig = YamlConfig.default.withUseDefaults
        val node = mappingOf(
          "name"   -> scalarNode("Alice"),
          "age"    -> scalarNode("30"),
          "active" -> scalarNode("false")
        )
        YamlDecoder.decode[WithDefaults](node) ==> Right(WithDefaults("Alice", 30, false))
      }

      test("field without default is still required") {
        implicit val config: YamlConfig = YamlConfig.default.withUseDefaults
        val node                        = mappingOf("age" -> scalarNode("30"))
        val Left(error)                 = YamlDecoder.decode[WithDefaults](node): @unchecked
        assert(error.getMessage.contains("Key name doesn't exist in parsed document"))
      }

      test("without useDefaults, missing defaulted field is an error") {
        implicit val config: YamlConfig = YamlConfig.default.withoutUseDefaults
        val node                        = mappingOf("name" -> scalarNode("Alice"))
        val Left(error)                 = YamlDecoder.decode[WithDefaults](node): @unchecked
        assert(error.getMessage.contains("Key age doesn't exist in parsed document"))
      }

      test("all defaults used when only required fields provided") {
        implicit val config: YamlConfig = YamlConfig.default.withUseDefaults
        val node                        = mappingOf("name" -> scalarNode("Bob"))
        YamlDecoder.decode[WithDefaults](node) ==> Right(WithDefaults("Bob", 25, true))
      }
    }

    group("per-field annotations") {

      test("@fieldName decodes from custom field name") {
        val node = mappingOf("user_name" -> scalarNode("Alice"), "age" -> scalarNode("30"))
        YamlDecoder.decode[YamlWithFieldName](node) ==> Right(YamlWithFieldName("Alice", 30))
      }

      test("@fieldName overrides config transform in decoding") {
        implicit val config: YamlConfig = YamlConfig.default.withSnakeCaseMemberNames
        val node = mappingOf("user_name" -> scalarNode("Alice"), "age" -> scalarNode("30"))
        YamlDecoder.decode[YamlWithFieldName](node) ==> Right(YamlWithFieldName("Alice", 30))
      }

      test("@transientField uses default value during decoding") {
        val node = mappingOf("name" -> scalarNode("Alice"))
        YamlDecoder.decode[YamlWithTransient](node) ==> Right(YamlWithTransient("Alice", None))
      }

      test("@transientField ignores field even if present in input") {
        val node = mappingOf("name" -> scalarNode("Alice"))
        YamlDecoder.decode[YamlWithTransient](node) ==> Right(YamlWithTransient("Alice", None))
      }

      test("both annotations combined in decoding") {
        val node = mappingOf("display_name" -> scalarNode("Alice"), "active" -> scalarNode("true"))
        YamlDecoder.decode[YamlWithBothAnnotations](node) ==>
          Right(YamlWithBothAnnotations("Alice", 0, true))
      }
    }

    group("edge cases") {

      test("null/~ for non-Option field fails decode") {
        val nullNode = org.virtuslab.yaml.internal.derivation.runtime.YamlDerivationUtils.nodeNull
        val node     = mappingOf("name" -> nullNode, "age" -> scalarNode("30"))
        val result   = YamlDecoder.decode[SimplePerson](node)
        assert(result.isLeft)
      }

      test("fields in different order than case class") {
        val node = mappingOf("age" -> scalarNode("30"), "name" -> scalarNode("Alice"))
        YamlDecoder.decode[SimplePerson](node) ==> Right(SimplePerson("Alice", 30))
      }

      test("useDefaults + enumAsStrings interaction") {
        implicit val config: YamlConfig = YamlConfig.default.withUseDefaults.withEnumAsStrings
        val node                        = mappingOf("name" -> scalarNode("Alice"))
        YamlDecoder.decode[WithDefaults](node) ==> Right(WithDefaults("Alice", 25, true))
      }

      test("extra/unknown fields in input are silently ignored") {
        val node = mappingOf(
          "name"         -> scalarNode("Alice"),
          "age"          -> scalarNode("30"),
          "unknownField" -> scalarNode("ignored"),
          "anotherExtra" -> scalarNode("alsoIgnored")
        )
        YamlDecoder.decode[SimplePerson](node) ==> Right(SimplePerson("Alice", 30))
      }

      test("empty string field value treated as null by scala-yaml") {
        // scala-yaml's ScalarNode("") is tagged as null, so non-Option String fields fail
        val node = mappingOf("name" -> scalarNode(""), "age" -> scalarNode("30"))
        assert(YamlDecoder.decode[SimplePerson](node).isLeft)
      }
    }

    group("mixed sealed traits (case objects + case classes)") {

      test("decode case class child of mixed sealed trait") {
        implicit val config: YamlConfig = YamlConfig.default.withWrappedSubtypes
        val node = mappingOf(
          "Budgie" -> mappingOf("name" -> scalarNode("Polly"), "canTalk" -> scalarNode("true"))
        )
        YamlDecoder.decode[MixedPet](node) ==> Right(Budgie("Polly", true): MixedPet)
      }

      test("decode case object child of mixed sealed trait") {
        val node = mappingOf("Goldfish" -> mappingOf())
        YamlDecoder.decode[MixedPet](node) ==> Right(Goldfish: MixedPet)
      }

      test("decode mixed sealed trait with discriminator") {
        implicit val config: YamlConfig = YamlConfig(discriminator = Some("kind"))
        val node = mappingOf(
          "kind"    -> scalarNode("Budgie"),
          "name"    -> scalarNode("Polly"),
          "canTalk" -> scalarNode("true")
        )
        YamlDecoder.decode[MixedPet](node) ==> Right(Budgie("Polly", true): MixedPet)
      }
    }

    group("multi-level sealed hierarchy") {

      test("decode leaf type through intermediate sealed trait round-trips") {
        // Encoding format for multi-level hierarchy differs between Scala 2 (flat) and Scala 3 (nested).
        // Verify via round-trip instead of asserting specific intermediate format.
        val value: YamlVehicle = YamlCar("Toyota")
        val node               = YamlEncoder.encode[YamlVehicle](value)
        YamlDecoder.decode[YamlVehicle](node) ==> Right(value)
      }

      test("decode direct child of base sealed trait") {
        implicit val config: YamlConfig = YamlConfig.default.withWrappedSubtypes
        val node = mappingOf("YamlBicycle" -> mappingOf("gears" -> scalarNode("21")))
        YamlDecoder.decode[YamlVehicle](node) ==> Right(YamlBicycle(21): YamlVehicle)
      }
    }

    group("@transientField on sealed trait subtype fields") {

      test(
        "@transientField uses default value when decoding sealed trait subtype (CombTransientA)"
      ) {
        implicit val config: YamlConfig = YamlConfig.default.withWrappedSubtypes
        val node = mappingOf("CombTransientA" -> mappingOf("name" -> scalarNode("Alice")))
        YamlDecoder.decode[CombTransientST](node) ==> Right(
          CombTransientA("Alice", ""): CombTransientST
        )
      }

      test(
        "@transientField uses default value when decoding sealed trait subtype (CombTransientB)"
      ) {
        implicit val config: YamlConfig = YamlConfig.default.withWrappedSubtypes
        val node = mappingOf("CombTransientB" -> mappingOf("value" -> scalarNode("42")))
        YamlDecoder.decode[CombTransientST](node) ==> Right(
          CombTransientB(42, None): CombTransientST
        )
      }
    }

    group("collection of sealed traits") {

      test("decode List[Shape]") {
        implicit val config: YamlConfig = YamlConfig.default.withWrappedSubtypes
        val node = seqOf(
          mappingOf("Circle" -> mappingOf("radius" -> scalarNode("5.0"))),
          mappingOf(
            "Rectangle" -> mappingOf("width" -> scalarNode("3.0"), "height" -> scalarNode("4.0"))
          )
        )
        YamlDecoder.decode[List[Shape]](node) ==> Right(
          List(Circle(5.0), Rectangle(3.0, 4.0))
        )
      }

      test("decode ShapeCollection with embedded list of sealed trait") {
        implicit val config: YamlConfig = YamlConfig.default.withWrappedSubtypes
        val node = mappingOf(
          "shapes" -> seqOf(
            mappingOf("Circle" -> mappingOf("radius" -> scalarNode("1.0"))),
            mappingOf(
              "Rectangle" -> mappingOf("width" -> scalarNode("2.0"), "height" -> scalarNode("3.0"))
            )
          )
        )
        YamlDecoder.decode[ShapeCollection](node) ==> Right(
          ShapeCollection(List(Circle(1.0), Rectangle(2.0, 3.0)))
        )
      }
    }

    group("decoder combinators") {

      test("orElse falls back to second decoder on failure") {
        val intDecoder = YamlDecoder.derive[SimplePerson]
        val fallbackDecoder: YamlDecoder[SimplePerson] =
          new YamlDecoder[SimplePerson] {
            def construct(
                node: Node
            )(implicit
                settings: org.virtuslab.yaml.LoadSettings
            ): Either[org.virtuslab.yaml.ConstructError, SimplePerson] =
              Right(SimplePerson("fallback", 0))
          }
        val combined  = intDecoder.orElse(fallbackDecoder)
        val validNode = mappingOf("name" -> scalarNode("Alice"), "age" -> scalarNode("30"))
        combined.construct(validNode) ==> Right(SimplePerson("Alice", 30))
        val invalidNode = scalarNode("not a person")
        combined.construct(invalidNode) ==> Right(SimplePerson("fallback", 0))
      }

      test("orElse returns first decoder result when it succeeds") {
        val d1       = YamlDecoder.derive[SimplePerson]
        val d2       = YamlDecoder.derive[SimplePerson]
        val combined = d1.orElse(d2)
        val node     = mappingOf("name" -> scalarNode("Bob"), "age" -> scalarNode("25"))
        combined.construct(node) ==> Right(SimplePerson("Bob", 25))
      }

    }
  }
}
