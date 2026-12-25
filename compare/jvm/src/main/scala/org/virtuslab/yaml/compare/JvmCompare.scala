package org.virtuslab.yaml.compare

import java.io.StringReader
import java.util.concurrent.TimeUnit

import scala.compiletime.uninitialized

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory
import org.openjdk.jmh.annotations.*
import org.snakeyaml.engine.v2.api.LoadSettings
import org.snakeyaml.engine.v2.api.lowlevel.Compose
import org.snakeyaml.engine.v2.api.Load
import org.snakeyaml.engine.v2.parser.ParserImpl as EngineParser
import org.snakeyaml.engine.v2.scanner.StreamReader
import org.virtuslab.yaml.*
import org.virtuslab.yaml.internal.load.parse.ParserImpl
import org.virtuslab.yaml.internal.load.reader.Tokenizer
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor

/**
 * scala-yaml and other JVM YAML libraries on the same inputs, at three levels (see
 * compare/README.md): `events` reads every parser event, `tree` builds the library's node tree,
 * `load` builds plain data (maps, lists, scalars). Benchmark names are `<implementation>_<level>`.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Array(Mode.Throughput))
@OutputTimeUnit(TimeUnit.SECONDS)
@Warmup(iterations = 4, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 5, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(value = 1, jvmArgs = Array("-Xms4g", "-Xmx4g", "-Xss4m"))
class JvmCompare {
  @Param(
    Array("cgmes-core.yml", "cgmes-dynamics.yml", "TC57CIM.yml", "docker-compose.yaml", "geo.yaml")
  )
  var file: String = uninitialized

  private var yaml: String                 = uninitialized
  private var snakeOptions: LoaderOptions  = uninitialized
  private var engineSettings: LoadSettings = uninitialized
  private var jacksonFactory: YAMLFactory  = uninitialized
  private var jacksonMapper: ObjectMapper  = uninitialized

  @Setup
  def setup(): Unit = {
    yaml = Inputs.read(file)
    snakeOptions = new LoaderOptions()
    snakeOptions.setCodePointLimit(Int.MaxValue)
    snakeOptions.setMaxAliasesForCollections(Int.MaxValue)
    engineSettings = LoadSettings.builder().setCodePointLimit(Int.MaxValue).build()
    jacksonFactory = YAMLFactory.builder().loaderOptions(snakeOptions).build()
    jacksonMapper = new ObjectMapper(jacksonFactory)
  }

  private def snake() = new Yaml(new SafeConstructor(snakeOptions))

  // scala-yaml: events are collected into a List, which is the public way to get them
  @Benchmark def scalayaml_events: Any = ParserImpl(Tokenizer.make(yaml)).getEvents()
  @Benchmark def scalayaml_tree: Any   = parseYaml(yaml)
  @Benchmark def scalayaml_load: Any   = parseYaml(yaml).flatMap(_.as[Any])

  @Benchmark def snakeyaml_events: Int = {
    val it = snake().parse(new StringReader(yaml)).iterator()
    var n  = 0
    while (it.hasNext) { it.next(); n += 1 }
    n
  }
  @Benchmark def snakeyaml_tree: Any = snake().compose(new StringReader(yaml))
  @Benchmark def snakeyaml_load: Any = snake().load[Any](yaml)

  @Benchmark def snakeyamlengine_events: Int = {
    val p = new EngineParser(engineSettings, new StreamReader(engineSettings, yaml))
    var n = 0
    while (p.hasNext) { p.next(); n += 1 }
    n
  }
  @Benchmark def snakeyamlengine_tree: Any = new Compose(engineSettings).composeString(yaml)
  @Benchmark def snakeyamlengine_load: Any = new Load(engineSettings).loadFromString(yaml)

  // Jackson's tokens are its event level; readTree builds plain data (a JsonNode tree)
  @Benchmark def jackson_events: Int = {
    val p = jacksonFactory.createParser(yaml)
    var n = 0
    while (p.nextToken() ne null) n += 1
    p.close()
    n
  }
  @Benchmark def jackson_load: Any = jacksonMapper.readTree(yaml)
}
