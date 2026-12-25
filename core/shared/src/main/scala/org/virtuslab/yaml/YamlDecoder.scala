package org.virtuslab.yaml

import scala.reflect.ClassTag
import scala.util.Try

import org.virtuslab.yaml.Node
import org.virtuslab.yaml.Node._

/**
 * A type class that provides a conversion from a [[Node]] into given type [[T]]
 */
trait YamlDecoder[T] { self =>
  def construct(node: Node)(implicit
      settings: LoadSettings = LoadSettings.empty
  ): Either[ConstructError, T]

  final def orElse[T1 >: T](that: => YamlDecoder[T1]): YamlDecoder[T1] = new YamlDecoder[T1] {
    override def construct(
        node: Node
    )(implicit settings: LoadSettings): Either[ConstructError, T1] =
      self.construct(node) match {
        case result @ Right(_) => result
        case Left(_)           => that.construct(node)
      }
  }

  final def widen[T1 >: T]: YamlDecoder[T1] = self.asInstanceOf[YamlDecoder[T1]]

  final def map[T1](f: T => T1): YamlDecoder[T1] = new YamlDecoder[T1] {
    override def construct(node: Node)(implicit
        settings: LoadSettings
    ): Either[ConstructError, T1] =
      self.construct(node).map(f)
  }

  final def mapError[T1](f: T => Either[ConstructError, T1]): YamlDecoder[T1] =
    new YamlDecoder[T1] {
      override def construct(node: Node)(implicit
          settings: LoadSettings
      ): Either[ConstructError, T1] =
        self.construct(node).flatMap(f)
    }

  final def flatMap[T1](f: T => YamlDecoder[T1]): YamlDecoder[T1] = new YamlDecoder[T1] {
    override def construct(node: Node)(implicit
        settings: LoadSettings
    ): Either[ConstructError, T1] =
      self.construct(node) match {
        case Right(result) => f(result).construct(node)
        case l @ Left(_)   => l.asInstanceOf[Left[ConstructError, Nothing]]
      }
  }
}

object YamlDecoder extends YamlDecoderCompanionCrossCompat {

  /** Special type - if its implicit is in scope then macros will log the derivation process.
    *
    * @see
    *   [[org.virtuslab.yaml.debug.logDerivationForYamlDecoder]] for details
    */
  sealed trait LogDerivation
  object LogDerivation extends LogDerivation

  def apply[T](implicit self: YamlDecoder[T]): YamlDecoder[T] = self

  def from[T](pf: PartialFunction[Node, Either[ConstructError, T]])(implicit
      classTag: ClassTag[T]
  ): YamlDecoder[T] = apply[T](pf)

  def apply[T](
      pf: PartialFunction[Node, Either[ConstructError, T]]
  )(implicit classTag: ClassTag[T]): YamlDecoder[T] =
    new YamlDecoder[T] {
      override def construct(
          node: Node
      )(implicit settings: LoadSettings = LoadSettings.empty): Either[ConstructError, T] =
        if (!isNullTag(node.tag) && pf.isDefinedAt(node)) pf(node)
        else cannotConstruct(node)
    }

  // The built-in decoders do what `apply` does, each for one kind of node, without building and
  // matching a partial function on every call
  private def forScalarNode[T](
      f: ScalarNode => Either[ConstructError, T]
  )(implicit classTag: ClassTag[T]): YamlDecoder[T] =
    new YamlDecoder[T] {
      override def construct(
          node: Node
      )(implicit settings: LoadSettings = LoadSettings.empty): Either[ConstructError, T] =
        node match {
          case scalar: ScalarNode if !isNullTag(scalar.tag) => f(scalar)
          case _                                            => cannotConstruct(node)
        }
    }

  private def forSequenceNode[T](
      f: (SequenceNode, LoadSettings) => Either[ConstructError, T]
  )(implicit classTag: ClassTag[T]): YamlDecoder[T] =
    new YamlDecoder[T] {
      override def construct(
          node: Node
      )(implicit settings: LoadSettings = LoadSettings.empty): Either[ConstructError, T] =
        node match {
          case sequence: SequenceNode if !isNullTag(sequence.tag) => f(sequence, settings)
          case _                                                  => cannotConstruct(node)
        }
    }

  private def forMappingNode[T](
      f: (MappingNode, LoadSettings) => Either[ConstructError, T]
  )(implicit classTag: ClassTag[T]): YamlDecoder[T] =
    new YamlDecoder[T] {
      override def construct(
          node: Node
      )(implicit settings: LoadSettings = LoadSettings.empty): Either[ConstructError, T] =
        node match {
          case mapping: MappingNode if !isNullTag(mapping.tag) => f(mapping, settings)
          case _                                               => cannotConstruct(node)
        }
    }

  // `tag == Tag.nullTag`. The core tags share a long prefix, so `equals` reads most of two strings
  // to tell them apart; a parsed node carries these very instances
  private def isNullTag(tag: Tag): Boolean =
    if (
      (tag eq Tag.str) || (tag eq Tag.map) || (tag eq Tag.seq) || (tag eq Tag.int) ||
      (tag eq Tag.float) || (tag eq Tag.boolean)
    ) false
    else tag == Tag.nullTag

  private def cannotConstruct[T](
      node: Node
  )(implicit classTag: ClassTag[T]): Left[ConstructError, T] = {
    val from =
      if (node.tag == Tag.nullTag) s"null (${node.tag.value})" else node.tag.value
    val name = classTag.runtimeClass.getName
    val position = node.pos match {
      case Some(range) => range.errorMsg
      case None        => ""
    }
    // as in `Range.errorMsg`: `stripMargin` only matters when the text has a margin character
    val message =
      if (from.indexOf('|') < 0 && position.indexOf('|') < 0)
        "Could't construct " + name + " from " + from + "\n" + position + "\n"
      else
        s"""|Could't construct $name from $from
            |$position
            |""".stripMargin
    Left(ConstructError.from(message))
  }

  private def cannotParse(value: Any, tpe: String, node: Node) = ConstructError.from(
    s"Cannot parse $value as $tpe",
    node,
    tpe
  )

  // `replaceAll` would compile a regex on every call
  private def removeUnderscores(string: String): String =
    if (string.indexOf('_') < 0) string else string.replace("_", "")

  // `Tag.nan`, `Tag.plusInfinity`, `Tag.minusInfinity`, `Tag.truePattern` and `Tag.falsePattern`
  // without the regex engine; those patterns stay the definition

  // every non-finite float is `.xyz` after an optional sign; this rules out most numbers at once
  private def mayBeNonFinite(value: String): Boolean = {
    val n = value.length
    (n == 4 || n == 5) && value.charAt(n - 4) == '.'
  }

  private def isNaN(value: String): Boolean =
    mayBeNonFinite(value) && (value == ".nan" || value == ".NaN" || value == ".NAN")

  private def isPlusInfinity(value: String): Boolean =
    mayBeNonFinite(value) && (value == ".inf" || value == ".Inf" || value == ".INF" ||
      value == "+.inf" || value == "+.Inf" || value == "+.INF")

  private def isMinusInfinity(value: String): Boolean =
    mayBeNonFinite(value) && (value == "-.inf" || value == "-.Inf" || value == "-.INF")

  // For an optionally signed run of at most 18 ASCII digits with no leading zero (which would make
  // it octal): the value as the narrowest of Byte, Short, Int and Long, as `Byte.decode` and its
  // siblings read it. `null` for anything else.
  private def plainDecimal(value: String): Any = {
    val length = value.length
    val sign   = if (length > 0) value.charAt(0) else ' '
    var i      = if (sign == '-' || sign == '+') 1 else 0
    val digits = length - i
    if (digits < 1 || digits > 18 || (digits > 1 && value.charAt(i) == '0')) null
    else {
      var number = 0L
      while (i < length && value.charAt(i) >= '0' && value.charAt(i) <= '9') {
        number = number * 10 + (value.charAt(i) - '0')
        i += 1
      }
      if (i < length) null
      else {
        if (sign == '-') number = -number
        if (number.toByte == number) number.toByte
        else if (number.toShort == number) number.toShort
        else if (number.toInt == number) number.toInt
        else number
      }
    }
  }

  private def normalizeInt(string: String): String = {
    val octal = if (string.startsWith("0o")) string.stripPrefix("0o").prepended('0') else string
    removeUnderscores(octal)
  }

  implicit def forInt: YamlDecoder[Int] = intDecoder

  // the built-in scalar decoders are built once, not on every summon
  private lazy val intDecoder: YamlDecoder[Int] = forScalarNode { s =>
    val value = s.value
    Try(java.lang.Integer.decode(normalizeInt(value)).toInt).toEither.left
      .map(ConstructError.from(_, "Int", s))
  }

  implicit def forLong: YamlDecoder[Long] = longDecoder

  private lazy val longDecoder: YamlDecoder[Long] = forScalarNode { s =>
    val value = s.value
    Try(java.lang.Long.decode(normalizeInt(value)).toLong).toEither.left
      .map(ConstructError.from(_, "Long", s))
  }

  implicit def forDouble: YamlDecoder[Double] = doubleDecoder

  private lazy val doubleDecoder: YamlDecoder[Double] = forScalarNode { s =>
    val value = s.value
    if (isNaN(value)) {
      Right(Double.NaN)
    } else if (isPlusInfinity(value)) {
      Right(Double.PositiveInfinity)
    } else if (isMinusInfinity(value)) {
      Right(Double.NegativeInfinity)
    } else {
      Try(java.lang.Double.parseDouble(removeUnderscores(value))).toEither.left
        .map(ConstructError.from(_, "Double", s))
    }
  }

  private def isNonFiniteFloat(value: String): Boolean =
    isNaN(value) || isPlusInfinity(value) || isMinusInfinity(value)

  def forDoublePrecise: YamlDecoder[Double] = doublePreciseDecoder

  private lazy val doublePreciseDecoder: YamlDecoder[Double] = forScalarNode { s =>
    val value = s.value
    forDouble.construct(s).flatMap { n =>
      val ns = n.toString
      if (ns == value || isNonFiniteFloat(value)) Right(n)
      else Left(ConstructError.from(s"Double, decoded $ns", s))
    }
  }

  implicit def forFloat: YamlDecoder[Float] = floatDecoder

  private lazy val floatDecoder: YamlDecoder[Float] = forScalarNode { s =>
    val value = s.value
    if (isNaN(value)) {
      Right(Float.NaN)
    } else if (isPlusInfinity(value)) {
      Right(Float.PositiveInfinity)
    } else if (isMinusInfinity(value)) {
      Right(Float.NegativeInfinity)
    } else {
      Try(java.lang.Float.parseFloat(removeUnderscores(value))).toEither.left
        .map(ConstructError.from(_, "Float", s))
    }
  }

  def forFloatPrecise: YamlDecoder[Float] = floatPreciseDecoder

  private lazy val floatPreciseDecoder: YamlDecoder[Float] = forScalarNode { s =>
    val value = s.value
    forFloat.construct(s).flatMap { n =>
      val ns = n.toString
      if (ns == value || isNonFiniteFloat(value)) Right(n)
      else Left(ConstructError.from(s"Float, decoded $ns", s))
    }
  }

  implicit def forShort: YamlDecoder[Short] = shortDecoder

  private lazy val shortDecoder: YamlDecoder[Short] = forScalarNode { s =>
    val value = s.value
    Try(java.lang.Short.decode(normalizeInt(value)).toShort).toEither.left
      .map(ConstructError.from(_, "Short", s))
  }

  implicit def forByte: YamlDecoder[Byte] = byteDecoder

  private lazy val byteDecoder: YamlDecoder[Byte] = forScalarNode { s =>
    val value = s.value
    Try(java.lang.Byte.decode(normalizeInt(value)).toByte).toEither.left
      .map(ConstructError.from(_, "Byte", s))
  }

  implicit def forBoolean: YamlDecoder[Boolean] = booleanDecoder

  private lazy val booleanDecoder: YamlDecoder[Boolean] = forScalarNode { s =>
    val value = s.value
    if (value == "false" || value == "False" || value == "FALSE") {
      Right(false)
    } else if (value == "true" || value == "True" || value == "TRUE") {
      Right(true)
    } else {
      Left(cannotParse(value, "Boolean", s))
    }
  }

  implicit def forBigInt: YamlDecoder[BigInt] = bigIntDecoder

  private lazy val bigIntDecoder: YamlDecoder[BigInt] = forScalarNode { s =>
    val value = s.value
    Try(BigInt(normalizeInt(value))).toEither.left
      .map(ConstructError.from(_, "BigInt", s))
  }

  implicit def forBigDecimal: YamlDecoder[BigDecimal] = bigDecimalDecoder

  private lazy val bigDecimalDecoder: YamlDecoder[BigDecimal] = forScalarNode { s =>
    val value = s.value

    Try(BigDecimal(removeUnderscores(value))).toEither.left
      .map(ConstructError.from(_, "BigDecimal", s))
  }

  /**
   * Decodes by tag: the core schema tags to the corresponding Scala values, any other tag with the
   * constructor that [[LoadSettings]] registers for it. Without one, a collection decodes by its
   * shape (`Map[Any, Any]` or `Seq[Any]`) and a scalar is an error.
   */
  implicit def forAny: YamlDecoder[Any] = anyDecoder

  private lazy val anyDecoder: YamlDecoder[Any] = new YamlDecoder[Any] {
    // the narrowest of the integer types that reads the value
    private def constructInt(node: Node)(implicit settings: LoadSettings) =
      forByte
        .widen[Any]
        .orElse(forShort.widen)
        .orElse(forInt.widen)
        .orElse(forLong.widen)
        .orElse(forBigInt.widen)
        .construct(node)

    // Float or Double when it prints as it was written, otherwise BigDecimal; like
    // `forFloatPrecise.orElse(forDoublePrecise).orElse(forBigDecimal)`, without building the errors
    // of the types that are passed over
    private def constructFloat(node: ScalarNode)(implicit
        settings: LoadSettings
    ): Either[ConstructError, Any] = {
      val value = node.value
      if (isNaN(value)) Right(Float.NaN)
      else if (isPlusInfinity(value)) Right(Float.PositiveInfinity)
      else if (isMinusInfinity(value)) Right(Float.NegativeInfinity)
      else {
        val digits      = removeUnderscores(value)
        var result: Any = null
        try {
          val float = java.lang.Float.parseFloat(digits)
          if (float.toString == value) result = float
          else {
            val double = java.lang.Double.parseDouble(digits)
            if (double.toString == value) result = double
          }
        } catch { case _: NumberFormatException => }
        if (result != null) Right(result) else forBigDecimal.construct(node)
      }
    }

    // built once: decoding a collection would otherwise build them for every node
    private lazy val mapDecoder = forMap[Any, Any](this, this)
    private lazy val seqDecoder = forSeq[Any](this)

    private def constructMap(node: Node)(implicit settings: LoadSettings) =
      mapDecoder.construct(node)
    private def constructSeq(node: Node)(implicit settings: LoadSettings) =
      seqDecoder.construct(node)

    def construct(node: Node)(implicit settings: LoadSettings = LoadSettings.empty) = node match {
      // the most frequent nodes first, by the identity of their tag (see `isNullTag`)
      case scalar: ScalarNode if scalar.tag eq Tag.str       => Right(scalar.value)
      case mapping: MappingNode if mapping.tag eq Tag.map    => constructMap(mapping)
      case sequence: SequenceNode if sequence.tag eq Tag.seq => constructSeq(sequence)
      case ScalarNode(_, Tag.nullTag) =>
        Right(None)
      case node @ ScalarNode(_, Tag.boolean) =>
        forBoolean.construct(node)
      case node @ ScalarNode(value, Tag.int) =>
        val number = plainDecimal(value)
        if (number != null) Right(number) else constructInt(node)
      case node @ ScalarNode(_, Tag.float) => constructFloat(node)
      case ScalarNode(value, Tag.str) =>
        Right(value)
      case MappingNode(_, Tag.map)  => constructMap(node)
      case SequenceNode(_, Tag.seq) => constructSeq(node)
      case _ =>
        settings.constructors.get(node.tag) match {
          case Some(decoder) => decoder.construct(node)
          // a collection with a tag nobody constructs is what its shape says
          case None if node.isInstanceOf[MappingNode]  => constructMap(node)
          case None if node.isInstanceOf[SequenceNode] => constructSeq(node)
          case None =>
            Left(
              ConstructError.from(
                s"""|Could't construct runtime instance of ${node.tag}
                    |${node.pos.map(_.errorMsg).getOrElse("")}
                    |If you're using custom datatype consider using yaml.as[MyType] instead of Any
                    |Or define LoadSettings where you'll specify how to construct ${node.tag}
                    |""".stripMargin
              )
            )
        }
    }
  }

  implicit def forOption[T](implicit c: YamlDecoder[T]): YamlDecoder[Option[T]] =
    new YamlDecoder[Option[T]] {
      override def construct(
          node: Node
      )(implicit settings: LoadSettings): Either[ConstructError, Option[T]] =
        if (isNullTag(node.tag)) Right(None)
        else c.construct(node).map(Option(_))
    }

  // the nodes are decoded in order, up to the first failure, into a collection of their own kind
  private def constructFromNodes[T](nodes: Seq[Node], settings: LoadSettings)(implicit
      c: YamlDecoder[T]
  ): Either[ConstructError, Seq[T]] = {
    val remaining               = nodes.iterator
    val decoded                 = nodes.iterableFactory.newBuilder[T]
    var failure: ConstructError = null
    while ((failure eq null) && remaining.hasNext)
      c.construct(remaining.next())(settings) match {
        case Right(value) => decoded += value
        case Left(error)  => failure = error
      }
    if (failure eq null) Right(decoded.result()) else Left(failure)
  }

  implicit def forList[T](implicit c: YamlDecoder[T]): YamlDecoder[List[T]] = forSequenceNode {
    (node, settings) => constructFromNodes[T](node.nodes, settings).map(_.toList)
  }

  implicit def forSeq[T](implicit c: YamlDecoder[T]): YamlDecoder[Seq[T]] = forSequenceNode {
    (node, settings) => constructFromNodes[T](node.nodes, settings)
  }

  implicit def forSet[T](implicit c: YamlDecoder[T]): YamlDecoder[Set[T]] = forSequenceNode {
    (node, settings) => constructFromNodes[T](node.nodes, settings).map(_.toSet)
  }

  implicit def forMap[K, V](implicit
      keyDecoder: YamlDecoder[K],
      valueDecoder: YamlDecoder[V]
  ): YamlDecoder[Map[K, V]] = forMappingNode { (node, settings) =>
    // entries are decoded in order, up to the first failure
    val entries                 = node.mappings.iterator
    val decoded                 = Map.newBuilder[K, V]
    var failure: ConstructError = null
    while ((failure eq null) && entries.hasNext) {
      val (key, value) = entries.next()
      keyDecoder.construct(key)(settings) match {
        case Right(k) =>
          valueDecoder.construct(value)(settings) match {
            case Right(v)    => decoded += (k -> v)
            case Left(error) => failure = error
          }
        case Left(error) => failure = error
      }
    }
    if (failure eq null) Right(decoded.result()) else Left(failure)
  }

  implicit def forString: YamlDecoder[String] = stringDecoder

  private lazy val stringDecoder: YamlDecoder[String] = forScalarNode(scalar => Right(scalar.value))

}
