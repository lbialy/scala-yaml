package org.virtuslab.yaml.benchmark

import org.virtuslab.yaml.*
import org.openjdk.jmh.annotations.{Benchmark, Param, Setup}
import org.virtuslab.yaml.benchmark.DockerCompose.DockerCompose
import org.virtuslab.yaml.benchmark.GeoYaml.GeoYaml

import scala.compiletime.uninitialized
import scala.io.Source
import scala.util.Using

// Decoding alone: each input is parsed to a Node once in setup, so these measure YamlDecoder and
// the derived decoders, not the parser. DecodeAnyBench is `as[Any]` (the core schema decoders,
// Map/Seq construction, numbers); DecodeStructBench is derived case classes and enums.
object DecodeBench {
  def read(name: String): String = {
    val path = if (name.endsWith(".yml")) s"/linkml/$name" else s"/$name"
    Using.resource(getClass.getResourceAsStream(path)) { in =>
      Source.fromInputStream(in, "UTF-8").mkString
    }
  }

  def node(name: String): Node =
    parseYaml(read(name)).fold(e => throw new Exception(e.msg), identity)
}

class DecodeAnyBench extends CommonParams {
  @Param(Array("cgmes-core.yml", "TC57CIM.yml", "docker-compose.yaml", "geo.yaml"))
  var name: String = uninitialized

  private var node: Node = uninitialized

  @Setup
  def setup(): Unit = node = DecodeBench.node(name)

  @Benchmark
  def nodeToAny: Either[YamlError, Any] = node.as[Any]
}

class DecodeStructBench extends CommonParams {
  @Param(Array("docker-compose.yaml", "geo.yaml"))
  var name: String = uninitialized

  private var node: Node = uninitialized

  @Setup
  def setup(): Unit = node = DecodeBench.node(name)

  @Benchmark
  def nodeToStruct: Either[YamlError, Any] = name match {
    case "docker-compose.yaml" => node.as[DockerCompose]
    case "geo.yaml"            => node.as[GeoYaml]
  }
}
