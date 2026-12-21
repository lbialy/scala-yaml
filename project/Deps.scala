import sbt._

object Deps {
  // Single place to bump Hearth.
  val hearthVersion = "0.4.7"
  val munitVersion  = "1.3.6"
  val pprintVersion = "0.9.6"

  lazy val hearthCrossQuotes = "com.kubuszok" %% "hearth-cross-quotes" % hearthVersion

  lazy val munit = "org.scalameta" %% "munit" % munitVersion

  lazy val osLib = "com.lihaoyi" %% "os-lib" % "0.11.10"

  lazy val pprint = "com.lihaoyi" %% "pprint" % pprintVersion
}
