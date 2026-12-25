package org.virtuslab.yaml.benchmark

import microbench.run
import microbench.suite

/**
 * The JMH benchmarks of `benchmark/` on Scala Native, run by SMH (Scala MicroBenchmark Harness,
 * https://github.com/WojciechMazur/scala-benchmark). It takes JMH's command-line options:
 * `sbt "benchmarkNative/run -f 2 -wi 3 -i 5 -prof gc CorpusBench"`.
 */
object NativeBenchMain {
  def main(args: Array[String]): Unit =
    run(args.toSeq)(
      suite[CorpusBench],
      suite[ParsingBench],
      suite[ComposeBench],
      suite[DecodeAnyBench],
      suite[DecodeStructBench]
    )
}
