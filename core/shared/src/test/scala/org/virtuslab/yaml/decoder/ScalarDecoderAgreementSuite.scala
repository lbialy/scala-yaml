package org.virtuslab.yaml.decoder

import scala.util.Random
import scala.util.Try

import org.virtuslab.yaml._
import org.virtuslab.yaml.Node.ScalarNode

/** The built-in scalar decoders (and `forAny` on scalars) against a copy of their first, plain
  * implementations: the same values with the same runtime types, and the same errors.
  */
class ScalarDecoderAgreementSuite extends munit.FunSuite {

  private object Old {
    private def cannotParse(value: Any, tpe: String, node: Node) =
      ConstructError.from(s"Cannot parse $value as $tpe", node, tpe)

    private def normalizeInt(string: String): String = {
      val octal = if (string.startsWith("0o")) string.stripPrefix("0o").prepended('0') else string
      octal.replaceAll("_", "")
    }

    private def decoder[T](name: String)(f: ScalarNode => Either[ConstructError, T]) =
      new YamlDecoder[T] {
        def construct(node: Node)(implicit settings: LoadSettings): Either[ConstructError, T] =
          node match {
            case s: ScalarNode if s.tag != Tag.nullTag => f(s)
            case _ =>
              val from =
                if (node.tag == Tag.nullTag) "null (" + node.tag.value + ")" else node.tag.value
              Left(
                ConstructError.from(
                  s"""|Could't construct $name from $from
                      |${node.pos.map(_.errorMsg).getOrElse("")}
                      |""".stripMargin
                )
              )
          }
      }

    private def number[T](name: String, tpe: String)(parse: String => T) =
      decoder[T](name) { s =>
        Try(parse(s.value)).toEither.left.map(ConstructError.from(_, tpe, s))
      }

    val byte  = number("byte", "Byte")(v => java.lang.Byte.decode(normalizeInt(v)).toByte)
    val short = number("short", "Short")(v => java.lang.Short.decode(normalizeInt(v)).toShort)
    val int   = number("int", "Int")(v => java.lang.Integer.decode(normalizeInt(v)).toInt)
    val long  = number("long", "Long")(v => java.lang.Long.decode(normalizeInt(v)).toLong)
    val bigInt =
      number("scala.math.BigInt", "BigInt")(v => BigInt(normalizeInt(v)))
    val bigDecimal =
      number("scala.math.BigDecimal", "BigDecimal")(v => BigDecimal(v.replaceAll("_", "")))

    private def isNonFinite(value: String): Boolean =
      Tag.nan.matches(value) || Tag.plusInfinity.matches(value) || Tag.minusInfinity.matches(value)

    val double = decoder[Double]("double") { s =>
      val value = s.value
      if (Tag.nan.matches(value)) Right(Double.NaN)
      else if (Tag.plusInfinity.matches(value)) Right(Double.PositiveInfinity)
      else if (Tag.minusInfinity.matches(value)) Right(Double.NegativeInfinity)
      else
        Try(java.lang.Double.parseDouble(value.replaceAll("_", ""))).toEither.left
          .map(ConstructError.from(_, "Double", s))
    }

    val float = decoder[Float]("float") { s =>
      val value = s.value
      if (Tag.nan.matches(value)) Right(Float.NaN)
      else if (Tag.plusInfinity.matches(value)) Right(Float.PositiveInfinity)
      else if (Tag.minusInfinity.matches(value)) Right(Float.NegativeInfinity)
      else
        Try(java.lang.Float.parseFloat(value.replaceAll("_", ""))).toEither.left
          .map(ConstructError.from(_, "Float", s))
    }

    val doublePrecise = decoder[Double]("double") { s =>
      double.construct(s).flatMap { n =>
        val ns = n.toString
        if (ns == s.value || isNonFinite(s.value)) Right(n)
        else Left(ConstructError.from(s"Double, decoded $ns", s))
      }
    }

    val floatPrecise = decoder[Float]("float") { s =>
      float.construct(s).flatMap { n =>
        val ns = n.toString
        if (ns == s.value || isNonFinite(s.value)) Right(n)
        else Left(ConstructError.from(s"Float, decoded $ns", s))
      }
    }

    val boolean = decoder[Boolean]("boolean") { s =>
      if (Tag.falsePattern.matches(s.value)) Right(false)
      else if (Tag.truePattern.matches(s.value)) Right(true)
      else Left(cannotParse(s.value, "Boolean", s))
    }

    def any(node: ScalarNode): Either[ConstructError, Any] = node.tag match {
      case Tag.nullTag => Right(None)
      case Tag.boolean => boolean.construct(node)
      case Tag.int =>
        byte
          .widen[Any]
          .orElse(short.widen)
          .orElse(int.widen)
          .orElse(long.widen)
          .orElse(bigInt.widen)
          .construct(node)
      case Tag.float =>
        floatPrecise
          .widen[Any]
          .orElse(doublePrecise.widen)
          .orElse(bigDecimal.widen)
          .construct(node)
      case _ => Right(node.value)
    }
  }

  private val curated: List[String] = {
    val integers = List(
      "0",
      "1",
      "127",
      "128",
      "255",
      "256",
      "32767",
      "32768",
      "2147483647",
      "2147483648",
      "4294967296",
      "9223372036854775807",
      "9223372036854775808",
      "18446744073709551616",
      "999999999999999999",
      "1000000000000000000",
      "123456789012345678901234567890"
    )
    val signed = integers.flatMap(i => List(i, "-" + i, "+" + i, "0" + i, "00" + i, i + "_"))
    val based =
      List("7", "10", "7F", "80", "7FFF", "8000", "7FFFFFFF", "80000000", "FFFFFFFFFFFFFFFF")
        .flatMap(d => List("0x" + d, "-0x" + d, "+0X" + d, "#" + d, "0o" + d, "-0o" + d, "0" + d))
    val floats = List(
      "0.0",
      "-0.0",
      "1.0",
      "1.5",
      "0.1",
      "-0.1",
      "3.14",
      "100.0",
      "1e10",
      "1E10",
      "1.0E10",
      "1.0E-10",
      "1.0e-10",
      "1.",
      ".5",
      "-.5",
      "+1.5",
      "1.50",
      "01.5",
      "7.697223",
      "47.543327",
      "0.001",
      "1.0E-4",
      "1.0E7",
      "1.0E21",
      "1.0E22",
      "3.4028235E38",
      "3.4028236E38",
      "1.4E-45",
      "4.9E-324",
      "1.7976931348623157E308",
      "1.8E308",
      "1e400",
      "-1e400",
      "16777216.0",
      "16777217.0",
      "0.30000000000000004",
      "1.100000023841858",
      "0.1000000000000000055511151231",
      "123456789.0",
      "1.23456789E8",
      "12345678.9",
      "3.141592653589793",
      "2.718281828459045235360",
      "1_000.5",
      "1__0",
      "_1",
      "1_",
      "Infinity",
      "-Infinity",
      "+Infinity",
      "NaN",
      "1f",
      "1d",
      "0x1p3",
      " 1.5",
      "1.5 ",
      "1.5\n",
      "1,5"
    )
    val words = List(
      "",
      " ",
      "~",
      "null",
      "true",
      "True",
      "TRUE",
      "tRue",
      "false",
      "False",
      "FALSE",
      "yes",
      "true\n",
      " false",
      ".nan",
      ".NaN",
      ".NAN",
      ".Nan",
      ".inf",
      ".Inf",
      ".INF",
      "+.inf",
      "+.Inf",
      "+.INF",
      "-.inf",
      "-.Inf",
      "-.INF",
      "-.iNf",
      "++.inf",
      ".inf\n",
      "-.nan",
      "abc",
      "0x",
      "0o",
      "0b1",
      "+",
      "-",
      ".",
      "_",
      "--1",
      "+-1",
      "-+1",
      "1-",
      "١٢٣",
      "１２３",
      "1²",
      "é",
      "1" * 400,
      "-" + "9" * 400,
      "0." + "3" * 400,
      "1" * 50 + ".5",
      "0" * 30 + "1",
      "1_" * 40
    )
    val boundaries =
      List("-129", "-32769", "-2147483649", "-9223372036854775809", "+128", "-999999999999999999")
    integers ++ boundaries ++ signed ++ based ++ floats ++ words
  }

  private val alphabet = "0123456789+-._eExXobnaifNAIFtrul #~١"

  private val short: Iterator[String] = {
    val one = alphabet.map(_.toString)
    val two = for (a <- one; b <- one) yield a + b
    (one ++ two).iterator
  }

  private val random: List[String] = {
    val rnd                        = new Random(42)
    val digits                     = "0123456789"
    def pick(from: String, n: Int) = List.fill(n)(from.charAt(rnd.nextInt(from.length))).mkString
    List.fill(1500)(pick(alphabet, 3 + rnd.nextInt(8))) ++
      List.fill(1500)(pick("+-", rnd.nextInt(2)) + pick(digits, 1 + rnd.nextInt(22))) ++
      List.fill(1500)(
        pick("-", rnd.nextInt(2)) + pick(digits, 1 + rnd.nextInt(10)) + "." + pick(
          digits,
          1 + rnd.nextInt(20)
        )
      ) ++
      List.fill(500)(
        java.lang.Double.toString(java.lang.Double.longBitsToDouble(rnd.nextLong()))
      ) ++
      List.fill(500)(java.lang.Float.toString(java.lang.Float.intBitsToFloat(rnd.nextInt()))) ++
      List.fill(500)(java.lang.Float.toString(rnd.nextInt(100000) / 1000f))
  }

  private val inputs: List[String] = curated ++ short.toList ++ random

  private val tags = List(Tag.str, Tag.int, Tag.float, Tag.boolean, Tag.nullTag)

  // value and runtime class (NaN is not equal to itself, and 1 == 1.toByte)
  private def shape(result: Either[ConstructError, Any]): Any = result match {
    case Right(value) => (value.getClass.getName, value.toString)
    // Scala Native puts an identity hash into BigDecimal's exception message
    case Left(error) =>
      (Option(error.errorMsg).map(_.replaceAll("@[0-9a-f]+", "@?")), error.node, error.expected)
  }

  private def agree[T](name: String, tag: Tag, actual: YamlDecoder[T], expected: YamlDecoder[T])(
      implicit loc: munit.Location
  ): Unit =
    inputs.foreach { value =>
      val node = new ScalarNode(value, tag)
      val a    = shape(actual.construct(node))
      val e    = shape(expected.construct(node))
      if (a != e) fail(s"$name on '$value' ($tag): $a, expected $e")
    }

  test("integer decoders") {
    agree("forByte", Tag.int, YamlDecoder.forByte, Old.byte)
    agree("forShort", Tag.int, YamlDecoder.forShort, Old.short)
    agree("forInt", Tag.int, YamlDecoder.forInt, Old.int)
    agree("forLong", Tag.int, YamlDecoder.forLong, Old.long)
    agree("forBigInt", Tag.int, YamlDecoder.forBigInt, Old.bigInt)
  }

  test("floating point decoders") {
    agree("forFloat", Tag.float, YamlDecoder.forFloat, Old.float)
    agree("forDouble", Tag.float, YamlDecoder.forDouble, Old.double)
    agree("forFloatPrecise", Tag.float, YamlDecoder.forFloatPrecise, Old.floatPrecise)
    agree("forDoublePrecise", Tag.float, YamlDecoder.forDoublePrecise, Old.doublePrecise)
    agree("forBigDecimal", Tag.float, YamlDecoder.forBigDecimal, Old.bigDecimal)
  }

  test("boolean decoder") {
    agree("forBoolean", Tag.boolean, YamlDecoder.forBoolean, Old.boolean)
  }

  test("forAny on scalars") {
    inputs.foreach { value =>
      (tags.map(new ScalarNode(value, _)) :+ ScalarNode(value)).foreach { node =>
        val a = shape(YamlDecoder.forAny.construct(node))
        val e = shape(Old.any(node))
        if (a != e) fail(s"forAny on '$value' (${node.tag}): $a, expected $e")
      }
    }
  }
}
