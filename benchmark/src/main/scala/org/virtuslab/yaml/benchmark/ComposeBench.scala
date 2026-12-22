package org.virtuslab.yaml.benchmark

import org.virtuslab.yaml.*
import org.openjdk.jmh.annotations.{Benchmark, Param, Setup}
import org.virtuslab.yaml.internal.load.compose.ComposerImpl
import org.virtuslab.yaml.internal.load.parse.{Event, ParserImpl}
import org.virtuslab.yaml.internal.load.reader.Tokenizer

import scala.compiletime.uninitialized
import scala.io.Source
import scala.util.Using

// The composer alone: the events are parsed once in setup. Not part of the gate; for profiling
// the composer, which is a small share of CorpusBench.fromStringToNode.
class ComposeBench extends CommonParams {
  @Param(Array("cgmes-core.yml", "cgmes-dynamics.yml", "TC57CIM.yml"))
  var name: String = uninitialized

  private var events: List[Event] = uninitialized

  @Setup
  def setup(): Unit = {
    val yaml = Using.resource(getClass.getResourceAsStream(s"/linkml/$name")) { in =>
      Source.fromInputStream(in, "UTF-8").mkString
    }
    events =
      ParserImpl(Tokenizer.make(yaml)).getEvents().fold(e => throw new Exception(e.msg), identity)
  }

  @Benchmark
  def fromEventsToNode: Either[YamlError, Node] = ComposerImpl.fromEvents(events)

}
