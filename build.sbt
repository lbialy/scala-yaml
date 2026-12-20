import BuildHelper.*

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
    resolvers += "Sonatype Central Snapshots" at "https://central.sonatype.com/repository/maven-snapshots/",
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
