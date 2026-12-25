package org.virtuslab.yaml.compare

import java.io.StringReader

import org.snakeyaml.engine.v2.api.LoadSettings
import org.snakeyaml.engine.v2.parser.ParserImpl as EngineParser
import org.snakeyaml.engine.v2.scanner.StreamReader
import org.virtuslab.yaml.internal.load.parse.ParserImpl
import org.virtuslab.yaml.internal.load.reader.Tokenizer
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml

/**
 * Prints the number of parser events each JVM implementation sees in each input, as JSON lines
 * like the other harnesses' `check` records, so that compare/report.py can tell that every
 * implementation read the whole input.
 */
object Check {
  def main(args: Array[String]): Unit = {
    val opts = new LoaderOptions()
    opts.setCodePointLimit(Int.MaxValue)
    val settings = LoadSettings.builder().setCodePointLimit(Int.MaxValue).build()
    for (file <- Inputs.files) {
      val yaml = Inputs.read(file)
      val counts = List(
        "scalayaml" -> ParserImpl(Tokenizer.make(yaml))
          .getEvents()
          .fold(e => sys.error(e.msg), _.size),
        "snakeyaml" -> {
          var n = 0; val it = new Yaml(opts).parse(new StringReader(yaml)).iterator()
          while (it.hasNext) { it.next(); n += 1 }; n
        },
        "snakeyamlengine" -> {
          var n = 0; val p = new EngineParser(settings, new StreamReader(settings, yaml))
          while (p.hasNext) { p.next(); n += 1 }; n
        }
      )
      for ((impl, n) <- counts)
        println(s"""{"record":"check","impl":"$impl","file":"$file","events":$n}""")
    }
  }
}
