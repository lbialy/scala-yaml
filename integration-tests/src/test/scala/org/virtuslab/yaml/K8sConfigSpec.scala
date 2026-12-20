package org.virtuslab.yaml

/**
 * Compares parsed events with libyaml's on a local corpus of Kubernetes configs.
 *
 * Opt-in: it needs LIB_YAML_PATH, an executable that prints libyaml events for
 * a file in yaml-test-suite format, and the configs under
 * integration-tests/src/test/resources/yaml/configs (gitignored). Without
 * either, the test is skipped.
 */
class K8sConfigSpec extends YamlRunnerSpec {

  private val libYamlPath = sys.env.get("LIB_YAML_PATH").filter(_.nonEmpty).map(os.Path(_))

  override def missingSetup: Option[String] =
    if (libYamlPath.isEmpty) Some("LIB_YAML_PATH is not set") else None

  override def resourcePath: String = "/yaml/configs"
  def createTestRunner(yamlPath: os.Path): TestRunner =
    K8sYamlTestRunner(yamlPath, libYamlPath.get)

}
