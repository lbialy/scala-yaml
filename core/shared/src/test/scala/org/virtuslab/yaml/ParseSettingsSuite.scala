package org.virtuslab.yaml

class ParseSettingsSuite extends munit.FunSuite {

  private def nested(n: Int): String = "[" * n + "a" + "]" * n

  test("the default maximum nesting depth is 50") {
    assertEquals(ParseSettings.default.maxNestingDepth, 50)
    assert(parseYaml(nested(50)).isRight)
    assert(parseYaml(nested(51)).isLeft)
  }

  test("callers that pass nothing compile and behave as before") {
    assertEquals(parseYaml("a: 1").map(_.tag.value), Right("tag:yaml.org,2002:map"))
    assert(parseManyYamls("a\n---\nb\n").isRight)
    assertEquals("a: 1".as[Map[String, Int]], Right(Map("a" -> 1)))
    assertEquals("- 1\n- 2".as[List[Int]], Right(List(1, 2)))
    assert("a".asNode.isRight)
    assertEquals(decodeYaml[Int]("1"), Right(1))
    assertEquals(decodeManyYamls[Int]("1\n---\n2\n"), Right(List(1, 2)))
  }

  test("explicit decoder and LoadSettings without ParseSettings still compile") {
    val decoder = implicitly[YamlDecoder[Int]]
    assertEquals("1".as[Int](decoder, LoadSettings.empty), Right(1))
    assertEquals(decodeYaml[Int]("1")(decoder, LoadSettings.empty), Right(1))
  }

  test("withMaxNestingDepth changes the limit and leaves the original alone") {
    val three = ParseSettings.default.withMaxNestingDepth(3)
    assertEquals(three.maxNestingDepth, 3)
    assertEquals(ParseSettings.default.maxNestingDepth, 50)
    assert(parseYaml(nested(3))(three).isRight)
    val err = parseYaml(nested(4))(three)
    assert(err.isLeft)
    assert(err.left.toOption.get.msg.contains("more than 3 levels"), err.toString)
  }

  test("a higher limit accepts what the default rejects") {
    val high = ParseSettings.default.withMaxNestingDepth(500)
    assert(parseYaml(nested(51)).isLeft)
    assert(parseYaml(nested(51))(high).isRight)
    assert(parseYaml(nested(500))(high).isRight)
    assert(parseYaml(nested(501))(high).isLeft)
  }

  test("the limit applies to parseManyYamls, decodeYaml, as and asMany") {
    val two = ParseSettings.default.withMaxNestingDepth(2)
    assert(parseManyYamls(nested(2) + "\n---\n" + nested(2))(two).isRight)
    assert(parseManyYamls(nested(2) + "\n---\n" + nested(3))(two).isLeft)
    assert(decodeYaml[List[List[String]]](nested(2))(implicitly, LoadSettings.empty, two).isRight)
    assert(
      decodeYaml[List[List[List[String]]]](nested(3))(implicitly, LoadSettings.empty, two).isLeft
    )
    assert(nested(3).asNode(two).isLeft)
    assert(nested(2).asNode(two).isRight)
    assert("[[a]]".as[List[List[String]]](implicitly, LoadSettings.empty, two).isRight)
    assert("[[[a]]]".as[List[List[List[String]]]](implicitly, LoadSettings.empty, two).isLeft)
    assert(
      "[[a]]\n---\n[[[b]]]"
        .asMany[List[List[List[String]]]](implicitly, LoadSettings.empty, two)
        .isLeft
    )
  }

  test("an implicit ParseSettings in scope is used") {
    implicit val settings: ParseSettings = ParseSettings.default.withMaxNestingDepth(1)
    assert(parseYaml("[a]").isRight)
    assert(parseYaml("[[a]]").isLeft)
    assert("[[a]]".as[List[List[String]]].isLeft)
    assert("[a]".as[List[String]].isRight)
  }

  test("block collections count too") {
    val one = ParseSettings.default.withMaxNestingDepth(1)
    assert(parseYaml("a: 1\nb: 2")(one).isRight)
    assert(parseYaml("a:\n  b: 1")(one).isLeft)
    assert(parseYaml("- a\n- b")(one).isRight)
    assert(parseYaml("- - a")(one).isLeft)
    assert(parseYaml("a:\n- b")(one).isLeft) // a mapping holding a sequence is two levels
  }

  test("a limit of 0 allows scalars only; a negative limit is refused") {
    val zero = ParseSettings.default.withMaxNestingDepth(0)
    assert(parseYaml("a")(zero).isRight)
    assert(parseYaml("[a]")(zero).isLeft)
    intercept[IllegalArgumentException](ParseSettings.default.withMaxNestingDepth(-1))
  }

  test("settings compare by value and print") {
    assertEquals(ParseSettings.default.withMaxNestingDepth(50), ParseSettings.default)
    assertNotEquals(ParseSettings.default.withMaxNestingDepth(7), ParseSettings.default)
    assertEquals(
      ParseSettings.default.withMaxNestingDepth(7).hashCode,
      ParseSettings.default.withMaxNestingDepth(7).hashCode
    )
    assertEquals(
      ParseSettings.default.toString,
      "ParseSettings(maxNestingDepth = 50, duplicateKeys = Error, multipleDocuments = Error, " +
        "maxAliasesForCollections = 50, comments = false, mergeKeys = true)"
    )
  }
}
