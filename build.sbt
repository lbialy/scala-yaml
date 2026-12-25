import BuildHelper.*
import com.typesafe.tools.mima.core.*
import scala.scalanative.build.Mode

def scala3Version        = "3.3.9"
def scala2Version        = "2.13.18"
def projectName          = "scala-yaml"
def localSnapshotVersion = "0.4.0-SNAPSHOT"
def isCI                 = System.getenv("CI") != null

enablePlugins(NoPublishPlugin)

inThisBuild(
  List(
    organization       := "org.virtuslab",
    crossScalaVersions := Seq(scala3Version, scala2Version),
    scalaVersion       := scala3Version,
    version ~= { dynVer =>
      if (isCI) dynVer
      else localSnapshotVersion // only for local publishing
    },
    homepage := Some(url("https://github.com/VirtusLab/scala-yaml")),
    licenses := List(
      "Apache-2.0" -> url("http://www.apache.org/licenses/LICENSE-2.0")
    ),
    developers := List(
      Developer(
        "lwronski",
        "Łukasz Wroński",
        "lukaszwronski97@gmail.com",
        url("https://github.com/lwronski")
      ),
      Developer(
        "kpodsiad",
        "Kamil Podsiadło",
        "kamilpodsiadlo44@gmail.com",
        url("https://github.com/kpodsiad")
      )
    ),
    testFrameworks += new TestFramework("munit.Framework")
  )
)

ThisBuild / scalafixDependencies += "com.github.liancheng" %% "organize-imports" % "0.6.0"

lazy val core = crossProject(JSPlatform, JVMPlatform, NativePlatform)
  .crossType(CrossType.Full)
  .withoutSuffixFor(JVMPlatform)
  .settings(
    name := projectName,
    scalacOptions ++= {
      if (scalaBinaryVersion.value == "3") List("-language:implicitConversions")
      else
        List(
          // The ported (Hearth) derivation uses Scala 3 syntax (`import x as Y`, `*` imports).
          "-Xsource:3",
          "-Wconf:cat=scala3-migration:s",
          "-language:higherKinds",
          "-language:implicitConversions",
          "-Ytasty-reader"
        )
    },
    // `%%%`: the Scala.js / Scala Native artifacts on those platforms (with `%%` the tests are not even discovered there)
    libraryDependencies ++= List(
      "com.kubuszok"  %%% "hearth"       % Deps.hearthVersion,
      "com.kubuszok"  %%% "hearth-munit" % Deps.hearthVersion % Test,
      "org.scalameta" %%% "munit"        % Deps.munitVersion  % Test,
      "com.lihaoyi"   %%% "pprint"       % Deps.pprintVersion % Test
    ),
    libraryDependencies ++= {
      if (scalaBinaryVersion.value == "3") List(compilerPlugin(Deps.hearthCrossQuotes))
      else
        List(
          // The macros refer to `scala.reflect.macros`, which Hearth does not bring in.
          "org.scala-lang" % "scala-reflect" % scalaVersion.value % Provided,
          compilerPlugin("org.typelevel" % "kind-projector" % "0.13.4" cross CrossVersion.full)
        )
    },
    // add pprint conditionally only on local machines
    libraryDependencies ++= {
      if (isCI) Nil
      else List("com.lihaoyi" %%% "pprint" % Deps.pprintVersion)
    }
  )
  .jvmSettings(
    // binary compatibility of `core` (JVM) with the last release; see the report for the accepted breaks
    mimaPreviousArtifacts := Set("org.virtuslab" %% "scala-yaml" % "0.3.3"),
    mimaBinaryIssueFilters ++= Seq(
      // Scala 3: the Mirror/inline macro internals of the old derivation (public only because `inline` needs it),
      // replaced by the Hearth macros in `internal.derivation`. Source-compatible: `derived` keeps its signature.
      ProblemFilters.exclude[MissingClassProblem]("org.virtuslab.yaml.DecoderMacros"),
      ProblemFilters.exclude[MissingClassProblem]("org.virtuslab.yaml.DecoderMacros$"),
      ProblemFilters.exclude[MissingClassProblem]("org.virtuslab.yaml.EncoderMacros"),
      ProblemFilters.exclude[MissingTypesProblem]("org.virtuslab.yaml.YamlEncoder$"),
      ProblemFilters
        .exclude[MissingTypesProblem]("org.virtuslab.yaml.YamlEncoderCrossCompanionCompat"),
      // Already missing on `main` before the derivation work (the presenter escapes non-printable characters now).
      ProblemFilters
        .exclude[DirectMissingMethodProblem]("org.virtuslab.yaml.YamlEncoder.isCharNonPrintable"),
      ProblemFilters.exclude[DirectMissingMethodProblem](
        "org.virtuslab.yaml.YamlEncoder.escapeSpecialCharacters"
      ),
      // Already different on `main`: the event model of the parser, which is being rewritten separately.
      ProblemFilters.exclude[Problem]("org.virtuslab.yaml.internal.load.*")
    )
  )
  .settings(docsSettings)

lazy val integration = project
  .in(file("integration-tests"))
  .dependsOn(core.jvm)
  .settings(
    name       := "integration",
    moduleName := "integration",
    libraryDependencies ++= List(
      Deps.munit,
      Deps.osLib,
      Deps.pprint
    ),
    Compile / doc / sources := Seq.empty
  )
  .enablePlugins(NoPublishPlugin)

lazy val benchmark = project
  .enablePlugins(JmhPlugin)
  .dependsOn(core.jvm)
  // CorpusBenchSuite renders events with the yaml-test-suite formatter.
  .dependsOn(integration % "test->compile")
  .settings(
    crossScalaVersions := Seq(scala3Version),
    libraryDependencies ++= List(
      Deps.munit
    ),
    Compile / doc / sources := Seq.empty
  )
  .enablePlugins(NoPublishPlugin)

// The JMH benchmarks of `benchmark/` on Scala Native, run by SMH (see perf/README.md, "Scala Native").
lazy val benchmarkNative = project
  .in(file("benchmark-native"))
  .enablePlugins(ScalaNativePlugin, NoPublishPlugin)
  .dependsOn(core.native)
  .settings(
    crossScalaVersions                                := Seq(scala3Version),
    libraryDependencies += "io.github.wojciechmazur" %%% "microbench" % "1.0.2-83744bb",
    Compile / unmanagedSourceDirectories += (benchmark / baseDirectory).value / "src" / "main" / "scala",
    Compile / unmanagedResourceDirectories += (benchmark / baseDirectory).value / "src" / "main" / "resources",
    nativeConfig ~= (_.withMode(Mode.releaseFull).withEmbedResources(true)),
    Compile / doc / sources := Seq.empty
  )

// scala-yaml against other JVM YAML libraries on the same inputs (see compare/README.md).
lazy val benchmarkCompare = project
  .in(file("compare/jvm"))
  .enablePlugins(JmhPlugin, NoPublishPlugin)
  .dependsOn(core.jvm)
  .settings(
    crossScalaVersions := Seq(scala3Version),
    libraryDependencies ++= List(
      "org.yaml"                         % "snakeyaml"                % "2.7",
      "org.snakeyaml"                    % "snakeyaml-engine"         % "3.2",
      "com.fasterxml.jackson.dataformat" % "jackson-dataformat-yaml" % "2.23.1"
    ),
    Compile / unmanagedResourceDirectories += (benchmark / baseDirectory).value / "src" / "main" / "resources",
    Compile / doc / sources := Seq.empty
  )
