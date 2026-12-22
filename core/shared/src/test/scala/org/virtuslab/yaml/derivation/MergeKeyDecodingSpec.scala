package org.virtuslab.yaml
package derivation

case class ComposeHealth(test: List[String], interval: String)
object ComposeHealth {
  implicit val codec: YamlCodec[ComposeHealth] = YamlCodec.derived[ComposeHealth]
}

case class ComposeService(
    image: String,
    restart: String,
    environment: Map[String, String],
    healthcheck: Option[ComposeHealth] = None
)
object ComposeService {
  implicit val codec: YamlCodec[ComposeService] = YamlCodec.derived[ComposeService]
}

case class ComposeFile(services: Map[String, ComposeService])
object ComposeFile {
  implicit val codec: YamlCodec[ComposeFile] = YamlCodec.derived[ComposeFile]
}

/** A Compose file with extension fields and merge keys, decoded into case classes. */
final class MergeKeyDecodingSpec extends munit.FunSuite {

  private val compose =
    """|# shared settings
       |x-defaults: &defaults
       |  restart: unless-stopped
       |  environment: &env
       |    TZ: UTC
       |    LOG_LEVEL: info
       |x-health: &health
       |  healthcheck:
       |    test: [CMD, curl, -f, "http://localhost"]
       |    interval: 30s
       |
       |services:
       |  web:
       |    <<: [*defaults, *health]
       |    image: nginx:1.27
       |  worker:
       |    <<: *defaults
       |    image: worker:latest
       |    restart: "no"
       |    environment:
       |      <<: *env
       |      LOG_LEVEL: debug
       |""".stripMargin

  test("a Compose file with x-defaults and merge keys decodes into case classes") {
    val expected = ComposeFile(
      Map(
        "web" -> ComposeService(
          "nginx:1.27",
          "unless-stopped",
          Map("TZ" -> "UTC", "LOG_LEVEL" -> "info"),
          Some(ComposeHealth(List("CMD", "curl", "-f", "http://localhost"), "30s"))
        ),
        "worker" -> ComposeService(
          "worker:latest",
          "no",
          Map("TZ" -> "UTC", "LOG_LEVEL" -> "debug")
        )
      )
    )
    assertEquals(decodeYaml[ComposeFile](compose), Right(expected))
    // and again from what the printer makes of the parsed file
    val printed = parseYaml(compose).map(_.asYaml).fold(e => fail(e.msg), identity)
    assertEquals(decodeYaml[ComposeFile](printed), Right(expected), printed)
  }

  test("with merge keys off the merged fields are missing") {
    val off = ParseSettings.default.withMergeKeys(false)
    assert(decodeYaml[ComposeFile](compose)(ComposeFile.codec, LoadSettings.empty, off).isLeft)
  }
}
