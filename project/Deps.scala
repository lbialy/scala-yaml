import sbt._

object Deps {
  // Single place to bump Hearth (a pinned snapshot for now; move to the 0.4.7 release when it is out).
  // The snapshots resolver in build.sbt can be dropped together with the snapshot version.
  val hearthVersion = "0.4.6-63-gdc5786aa-SNAPSHOT"

  lazy val hearth            = "com.kubuszok" %% "hearth"              % hearthVersion
  lazy val hearthCrossQuotes = "com.kubuszok" %% "hearth-cross-quotes" % hearthVersion
  lazy val hearthMunit       = "com.kubuszok" %% "hearth-munit"        % hearthVersion

  lazy val munit = "org.scalameta" %% "munit" % "1.3.6"

  lazy val osLib = "com.lihaoyi" %% "os-lib" % "0.11.10"

  lazy val pprint = "com.lihaoyi" %% "pprint" % "0.9.6"
}
