package org.virtuslab.yaml.benchmark

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.security.MessageDigest

import scala.util.Using

// Pins what the decode benchmarks produce, so a faster decoder must decode to the same values with
// the same runtime types (an Int must stay an Int, a List a List). A human regenerates digests
// when an intended change lands; the agent loop must not pass -Dregenerate=true.
class DecodeBenchSuite extends munit.FunSuite {

  private val regenerate = sys.props.get("regenerate").contains("true")

  private val anyFiles    = List("cgmes-core.yml", "TC57CIM.yml", "docker-compose.yaml", "geo.yaml")
  private val structFiles = List("docker-compose.yaml", "geo.yaml")

  for (file <- anyFiles)
    test(s"$file node to Any digest") {
      val bench = new DecodeAnyBench
      bench.name = file
      bench.setup()
      val value = bench.nodeToAny.fold(e => fail(s"$file failed to decode: $e"), identity)
      check(s"$file.any", render(value))
    }

  for (file <- structFiles)
    test(s"$file node to struct digest") {
      val bench = new DecodeStructBench
      bench.name = file
      bench.setup()
      val value = bench.nodeToStruct.fold(e => fail(s"$file failed to decode: $e"), identity)
      check(s"$file.struct", value.toString)
    }

  // Map entries sorted, so only content and types count, not iteration order.
  private def render(value: Any): String = value match {
    case m: Map[?, ?] =>
      m.iterator
        .map { case (k, v) => render(k) + ": " + render(v) }
        .toVector
        .sorted
        .mkString("Map{", ", ", "}")
    case l: List[?] => l.map(render).mkString("List[", ", ", "]")
    case s: Seq[?]  => s.map(render).mkString(s"${s.getClass.getName}[", ", ", "]")
    case s: Set[?]  => s.iterator.map(render).toVector.sorted.mkString("Set{", ", ", "}")
    case s: String  => "String(" + s + ")"
    case None       => "None"
    case other      => other.getClass.getSimpleName + "(" + other + ")"
  }

  private def check(key: String, rendered: String): Unit = {
    val actual = sha256Hex(rendered.getBytes(StandardCharsets.UTF_8))
    val expected =
      if (regenerate) writeDigest(key, actual)
      else loadExpectedDigest(key)
    assertEquals(actual, expected)
  }

  private def sha256Hex(bytes: Array[Byte]): String = {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    digest.map(b => f"${b & 0xff}%02x").mkString
  }

  private def writeDigest(key: String, digest: String): String = {
    val path = repoRoot.resolve(
      Paths.get("benchmark", "src", "test", "resources", "decode", s"$key.sha256")
    )
    Files.createDirectories(path.getParent)
    Files.write(path, (digest + "\n").getBytes(StandardCharsets.UTF_8))
    println(s"regenerated ${path.toAbsolutePath} $digest")
    digest
  }

  private def loadExpectedDigest(key: String): String = {
    val resource = s"/decode/$key.sha256"
    val stream   = getClass.getResourceAsStream(resource)
    if (stream == null)
      fail(
        s"missing $resource; regenerate with sbt -Dregenerate=true 'benchmark/testOnly *DecodeBenchSuite'"
      )
    Using.resource(stream)(in => scala.io.Source.fromInputStream(in, "UTF-8").mkString.trim)
  }

  private def repoRoot: Path = {
    var dir = Paths.get("").toAbsolutePath
    while (dir != null && !Files.exists(dir.resolve("build.sbt")))
      dir = dir.getParent
    if (dir == null) Paths.get("").toAbsolutePath else dir
  }
}
