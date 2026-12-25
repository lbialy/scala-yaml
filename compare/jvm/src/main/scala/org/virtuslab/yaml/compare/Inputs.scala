package org.virtuslab.yaml.compare

import scala.io.Source
import scala.util.Using

/** The inputs every implementation reads: the files of `benchmark/src/main/resources`. */
object Inputs {
  val files: List[String] =
    List("cgmes-core.yml", "cgmes-dynamics.yml", "TC57CIM.yml", "docker-compose.yaml", "geo.yaml")

  def read(name: String): String = {
    val path = if (name.endsWith(".yml")) s"/linkml/$name" else s"/$name"
    Using.resource(getClass.getResourceAsStream(path)) { in =>
      Source.fromInputStream(in, "UTF-8").mkString
    }
  }
}
