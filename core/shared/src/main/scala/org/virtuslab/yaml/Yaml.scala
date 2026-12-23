package org.virtuslab

import org.virtuslab.yaml.internal.dump.present.PresenterImpl
import org.virtuslab.yaml.internal.dump.serialize.SerializerImpl
import org.virtuslab.yaml.internal.load.compose.ComposerImpl
import org.virtuslab.yaml.internal.load.compose.EventSource
import org.virtuslab.yaml.internal.load.parse.Parser
import org.virtuslab.yaml.internal.load.parse.ParserImpl
import org.virtuslab.yaml.internal.load.reader.Tokenizer
import scala.annotation.tailrec

package object yaml {

  /**
    * Parse YAML from the given string, which holds one document.
    *
    * An input without a document (empty, or only comments and blank lines) is an empty node with
    * the value null, `ScalarNode("", Tag.nullTag)`, as an empty document is. With
    * [[ParseSettings.withComments]] on, that node carries the comments of the input.
    *
    * The input is read as YAML 1.2, whatever a `%YAML` directive says:
    *  - `%YAML 1.1` and `%YAML 1.2` are accepted, and so is a later minor version such as
    *    `%YAML 1.3`. There is no warning, although the specification asks for one. The rules of 1.1
    *    are not applied: `yes` is a string and `010` is not octal under `%YAML 1.1` either.
    *  - Another major version (`%YAML 2.0`), a malformed version, and two `%YAML` directives for
    *    one document are errors.
    */
  def parseYaml(str: String)(implicit
      parseSettings: ParseSettings = ParseSettings.default
  ): Either[YamlError, Node] = {
    val parser = ParserImpl(Tokenizer.make(str, parseSettings.comments), parseSettings)
    // the last of several documents: all of them have to be composed
    if (parseSettings.multipleDocuments eq MultipleDocuments.KeepLast) {
      parser.getEvents().flatMap { events =>
        if (parser.documentCount < 2) ComposerImpl.fromEvents(events, parseSettings)
        else
          ComposerImpl.multipleFromEvents(events, parseSettings).flatMap { nodes =>
            nodes.lastOption.toRight(new ComposerError("No events available"))
          }
      }
    } else {
      // the events are composed as they are parsed; what follows the first document is parsed for
      // its errors, which go before those of the composer
      val events = new EventSource.FromParser(parser)
      val first  = ComposerImpl.fromEvents(events, parseSettings)
      events.drain()
      if (events.failure ne null) Left(events.failure)
      else if (
        parser.documentCount < 2 || (parseSettings.multipleDocuments eq MultipleDocuments.KeepFirst)
      ) first
      else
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
    *
    * An input without a document (empty, or only comments and blank lines) gives `Nil`; its
    * comments are dropped, also with [[ParseSettings.withComments]] on.
    */
  def parseManyYamls(str: String)(implicit
      parseSettings: ParseSettings = ParseSettings.default
  ): Either[YamlError, List[Node]] =
    for {
      events <- {
        val parser = ParserImpl(Tokenizer.make(str, parseSettings.comments), parseSettings)
        parser.getEvents()
      }
      nodes <- ComposerImpl.multipleFromEvents(events, parseSettings)
    } yield nodes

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
   *
   * [[PrintSettings]] matters only when the encoder returns nodes that were parsed.
   */
    def asYaml(implicit
        encoder: YamlEncoder[T],
        printSettings: PrintSettings = PrintSettings.default
    ): String = {
      val node = encoder.asNode(t)
      node.asYaml
    }
  }

  implicit class NodeOps(val node: Node) extends AnyVal {

    /**
     * Write the node as YAML. A parsed node is written in the style of its source, a node built in
     * code in block style; [[PrintSettings.withSourceStyle]] turns the former off.
     */
    def asYaml(implicit printSettings: PrintSettings = PrintSettings.default): String = {
      val events = SerializerImpl.toEvents(node, printSettings)
      PresenterImpl.asString(events)
    }
  }

}
