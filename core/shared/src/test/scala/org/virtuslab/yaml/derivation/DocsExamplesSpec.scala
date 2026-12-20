package org.virtuslab.yaml
package derivation

import org.virtuslab.yaml.{StringOps => YamlStringOps}
import org.virtuslab.yaml.annotations.{fieldName, transientField}

// The examples of docs/_docs/derivation.md (Scala 2.13 syntax, which also compiles on Scala 3)

case class DocAddress(city: String, zipcode: String)
object DocAddress {
  implicit val codec: YamlCodec[DocAddress] = YamlCodec.derived[DocAddress]
}

case class DocPerson(name: String, age: Int, address: DocAddress, nickname: Option[String] = None)
object DocPerson {
  implicit val codec: YamlCodec[DocPerson] = YamlCodec.derived[DocPerson]
}

sealed trait DocShape
case class DocCircle(radius: Double)                   extends DocShape
case class DocRectangle(width: Double, height: Double) extends DocShape

case class DocServer(
    @fieldName("host-name") hostName: String,
    maxConnections: Int,
    @transientField cache: Int = 0
)

object DocConfig {
  implicit val config: YamlConfig = YamlConfig.default.withSnakeCaseMemberNames
    .withDiscriminator("type")

  implicit val shape: YamlCodec[DocShape]   = YamlCodec.derived[DocShape]
  implicit val server: YamlCodec[DocServer] = YamlCodec.derived[DocServer]
}

final class DocsExamplesSpec extends hearth.Suite {

  test("the Scala 2.13 example") {
    "name: John\nage: 30\naddress:\n  city: Ełk\n  zipcode: 19-300".as[DocPerson] ==>
      Right(DocPerson("John", 30, DocAddress("Ełk", "19-300"), None))
  }

  test("the configuration example") {
    import DocConfig._
    val yaml = YamlEncoder[DocShape].asNode(DocCircle(1.0)).asYaml
    assert(yaml.contains("type: DocCircle"), yaml)
    val serverYaml = YamlEncoder[DocServer].asNode(DocServer("a", 5, 7)).asYaml
    assert(
      serverYaml.contains("host-name: a") && serverYaml.contains("max_connections: 5"),
      serverYaml
    )
    assert(!serverYaml.contains("cache"), serverYaml)
  }
}
