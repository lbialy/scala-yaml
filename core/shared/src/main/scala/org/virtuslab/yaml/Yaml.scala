package org.virtuslab

import org.virtuslab.yaml.internal.dump.present.PresenterImpl
import org.virtuslab.yaml.internal.dump.serialize.SerializerImpl
import org.virtuslab.yaml.internal.load.DuplicateKeysCheck
import org.virtuslab.yaml.internal.load.compose.ComposerImpl
import org.virtuslab.yaml.internal.load.parse.{Event, EventKind}
import org.virtuslab.yaml.internal.load.parse.Parser
import org.virtuslab.yaml.internal.load.parse.ParserImpl
import org.virtuslab.yaml.internal.load.reader.Tokenizer
import scala.annotation.tailrec

package object yaml {

  /**
    * Parse YAML from the given string.
    */
  def parseYaml(str: String)(implicit
      parseSettings: ParseSettings = ParseSettings.default
  ): Either[YamlError, Node] =
    for {
      events <- {
        val parser = ParserImpl(Tokenizer.make(str), parseSettings)
        parser.getEvents()
      }
      node <- composeOne(events, parseSettings)
      node <- DuplicateKeysCheck(node, parseSettings.duplicateKeys)
    } yield node

  // `parseYaml` reads one document: what to do with a stream of several is a setting
  private def composeOne(
      events: List[Event],
      settings: ParseSettings
  ): Either[YamlError, Node] = {
    var documents = 0
    var rest      = events
    while ((rest ne Nil) && documents < 2) {
      if (rest.head.kind.isInstanceOf[EventKind.DocumentStart]) documents += 1
      rest = rest.tail
    }
    if (documents < 2) ComposerImpl.fromEvents(events, settings)
    else
      settings.multipleDocuments match {
        case MultipleDocuments.KeepFirst => ComposerImpl.fromEvents(events, settings)
        case MultipleDocuments.KeepLast =>
          ComposerImpl.multipleFromEvents(events, settings).flatMap { nodes =>
            nodes.lastOption.toRight(new ComposerError("No events available"))
          }
        case MultipleDocuments.Error =>
          Left(
            new ComposerError(
              "The input has more than one YAML document, but parseYaml reads one: use " +
                "parseManyYamls to read all of them, or set " +
                "ParseSettings.withMultipleDocuments(MultipleDocuments.KeepFirst) or " +
                "(MultipleDocuments.KeepLast)"
            )
          )
      }
  }

  /** Parse multiple YAML documents from the given string.
    */
  def parseManyYamls(str: String)(implicit
      parseSettings: ParseSettings = ParseSettings.default
  ): Either[YamlError, List[Node]] =
    for {
      events <- {
        val parser = ParserImpl(Tokenizer.make(str), parseSettings)
        parser.getEvents()
      }
      nodes <- ComposerImpl.multipleFromEvents(events, parseSettings)
      checked <- nodes.foldLeft[Either[YamlError, List[Node]]](Right(Nil)) { (acc, node) =>
        acc.flatMap(done => DuplicateKeysCheck(node, parseSettings.duplicateKeys).map(_ :: done))
      }
    } yield checked.reverse

  /**
   * Parse a YAML document from the given [[String]], returning either [[YamlError]] or [[T]].
   *
   * According to the specification:
   * - [[Parser]] takes input string and produces sequence of events
   * - then [[Composer]] produces a representation graph from events
   * - finally [[YamlDecoder]] (construct phase from the YAML spec) constructs data type [[T]] from the YAML representation.
   */
  def decodeYaml[T](str: String)(implicit
      c: YamlDecoder[T],
      settings: LoadSettings = LoadSettings.empty,
      parseSettings: ParseSettings = ParseSettings.default
  ): Either[YamlError, T] =
    for {
      node <- parseYaml(str)
      t    <- node.as[T]
    } yield t

  /**
   * Decode all YAML documents from the given [[String]], returning either [[YamlError]] or a list of [[T]].
   * The error will be the first failure in parsing or converting to [[T]].
   */
  def decodeManyYamls[T](str: String)(implicit
      c: YamlDecoder[T],
      settings: LoadSettings = LoadSettings.empty,
      parseSettings: ParseSettings = ParseSettings.default
  ): Either[YamlError, List[T]] =
    parseManyYamls(str).flatMap { nodes =>
      @tailrec
      def parseNodes(n: List[Node], out: List[T]): Either[YamlError, List[T]] =
        n match {
          case Nil => Right(out.reverse)
          case head :: tail =>
            head.as[T] match {
              case Left(error)  => Left(error)
              case Right(value) => parseNodes(tail, value :: out)
            }
        }

      parseNodes(nodes, Nil)
    }

  implicit class StringOps(val str: String) extends AnyVal {

    /**
     * Parse YAML from the given [[String]], returning either [[YamlError]] or [[T]].
     *
     * According to the specification:
     * - [[Parser]] takes input string and produces sequence of events
     * - then [[Composer]] produces a representation graph from events
     * - finally [[YamlDecoder]] (construct phase from the YAML spec) constructs data type [[T]] from the YAML representation.
     */
    def as[T](implicit
        c: YamlDecoder[T],
        settings: LoadSettings = LoadSettings.empty,
        parseSettings: ParseSettings = ParseSettings.default
    ): Either[YamlError, T] = decodeYaml[T](str)

    /**
     * Parse YAML from the given [[String]], returning either [[YamlError]] or a list of [[T]].
     * The error will be the first failure in parsing or converting to [[T]].
     */
    def asMany[T](implicit
        c: YamlDecoder[T],
        settings: LoadSettings = LoadSettings.empty,
        parseSettings: ParseSettings = ParseSettings.default
    ): Either[YamlError, List[T]] = decodeManyYamls[T](str)

    def asNode(implicit
        parseSettings: ParseSettings = ParseSettings.default
    ): Either[YamlError, Node] = parseYaml(str)
  }

  implicit class AnyOps[T](val t: T) extends AnyVal {

    /**
   * Serialize a [[T]] into a YAML string.
   *
   * According to the specification:
   * - [[YamlEncoder]] encode type [[T]] into [[Node]]
   * - [[Serializer]] serializes [[Node]] into sequence of [[Event]]s
   * - [[Presenter]] present [[Events]] as a character stream
   */
    def asYaml(implicit encoder: YamlEncoder[T]): String = {
      val node = encoder.asNode(t)
      node.asYaml
    }
  }

  implicit class NodeOps(val node: Node) extends AnyVal {
    def asYaml: String = {
      val events = SerializerImpl.toEvents(node)
      PresenterImpl.asString(events)
    }
  }

}
