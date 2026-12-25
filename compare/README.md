# compare: scala-yaml against other YAML libraries

Runs scala-yaml and popular YAML libraries of other languages on the same inputs and reports their
throughput side by side, relative to scala-yaml on the JVM. It is a local tool, not part of the build
or of CI.

```bash
compare/run.sh                      # everything; about 40-60 minutes
compare/run.sh --only jvm,native,c  # some harnesses
compare/run.sh --quick              # 1 short iteration each: checks that everything runs, numbers are not usable
```

Each run writes `compare/out/<time>/`: one `.jsonl` (or JMH `.json`) and `.log` per harness,
`settings.txt`, `failures.txt` when something failed or was skipped, and `report.md`, which is also
printed. A harness whose toolchain is missing is skipped. Re-render a report with
`python3 compare/report.py compare/out/<time>`.

## Inputs

The files of `benchmark/src/main/resources`, the same ones the JMH benchmarks use:

| File | Size | Events |
|---|---:|---:|
| `linkml/cgmes-core.yml` | 196 KB | 9,814 |
| `linkml/cgmes-dynamics.yml` | 812 KB | 42,240 |
| `linkml/TC57CIM.yml` | 2.9 MB | 156,021 |
| `docker-compose.yaml` | 2.4 KB | 246 |
| `geo.yaml` | 18 KB | 2,212 |

Every implementation with an event API must see the same number of events in each file; the report's
"Checks" section says whether they did.

## Levels

Libraries offer different layers, so each is measured at the levels it has:

- **events**: parse the input and read every parser event (no tree).
- **tree**: build the library's node tree, the representation with tags and styles, without converting
  scalars to native values.
- **load**: build plain data: maps, lists, strings, numbers. This is what most users call.

| Implementation | Language | events | tree | load |
|---|---|---|---|---|
| scala-yaml | Scala, JVM | `ParserImpl(...).getEvents()` (collected into a `List`) | `parseYaml` (`Node`) | `parseYaml(...).flatMap(_.as[Any])` |
| scala-yaml | Scala Native | `CorpusBench`/`ParsingBench` `fromStringToEvents` | `fromStringToNode` | - |
| SnakeYAML 2.x | Java | `Yaml.parse` | `Yaml.compose` | `Yaml.load` (`SafeConstructor`) |
| SnakeYAML Engine 3.x | Java | `ParserImpl` | `Compose.composeString` | `Load.loadFromString` |
| Jackson YAML 2.x | Java | `YAMLParser.nextToken` (tokens) | - | `ObjectMapper.readTree` (`JsonNode`) |
| PyYAML (pure) | Python | `yaml.parse` | `yaml.compose` | `yaml.load` (`SafeLoader`) |
| PyYAML (libyaml) | Python + C | same, `CSafeLoader` | | |
| ruamel.yaml | Python | `YAML(typ="rt", pure=True).parse` | `.compose` | `.load` |
| js-yaml | JavaScript | - | - | `load` |
| yaml (eemeli) | JavaScript | `Parser.parse` (CST tokens, see below) | `parseDocument` | `parse` |
| go-yaml v3 | Go | - | `Unmarshal` into `yaml.Node` | `Unmarshal` into `any` |
| goccy/go-yaml | Go | - | `parser.ParseBytes` (AST) | `Unmarshal` into `any` |
| saphyr | Rust | `saphyr_parser::Parser` | `MarkedYaml::load_from_str` | `Yaml::load_from_str` |
| yaml_serde | Rust | - | - | `from_str::<Value>` |
| libyaml | C | `yaml_parser_parse` | `yaml_parser_load` | - |
| Psych | Ruby (libyaml) | `Psych::Parser` with a counting handler | `Psych.parse_stream` | `Psych.safe_load` |
| YamlDotNet | C# | `Parser.MoveNext` | `YamlStream.Load` | `Deserializer.Deserialize<object>` |

Library versions are pinned by the build files of each harness (`build.sbt`, `requirements.txt`,
`package-lock.json`, `go.sum`, `Cargo.lock`, `Bench.csproj`) and recorded in the report.

## How it measures

- **JVM**: JMH (`compare/jvm`, sbt project `benchmarkCompare`), default `-f 1 -wi 4 -i 5 -w 1s -r 1s`,
  heap 4 GB. Override with `JMH="..." compare/run.sh`.
- **Scala Native**: SMH with the same options, on the `benchmark-native` binary. It needs the SMH build
  described in [`benchmark-native/README.md`](../benchmark-native/README.md).
- **Everything else**: one loop per harness, the same in each language: `WARMUP` seconds of calls (3),
  then `ITERS` iterations (5) of `ITER_TIME` seconds (1), each running at least one full parse. The
  score is the mean of the iterations' parses per second. Override with `WARMUP=... ITERS=...
  ITER_TIME=... compare/run.sh`.
- Each call parses the whole input from a string already in memory; no file I/O is measured.

## Caveats

- This compares libraries across languages and runtimes, on one machine, with simple harnesses outside
  the JVM. Treat differences under about 10% as noise, and close other heavy programs while it runs.
- The levels are close but not identical across libraries: a tree in one library keeps more (or less)
  than in another, and scala-yaml's events are collected into a `List` where the others are only
  iterated.
- **yaml (eemeli)** has no event API; its lowest public level, the CST parser, yields one token per
  document, so its "events" are not comparable one to one.
- **Jackson** reads tokens on top of SnakeYAML (2.x); its load level builds a `JsonNode` tree.
- **js-yaml** runs with `json: true`, which lets a later duplicate key win: `TC57CIM.yml` has the keys
  `10` and `'10'` in one mapping, which are the same property of a JavaScript object, and js-yaml rejects
  it otherwise.
- **Psych** `safe_load` permits `Date` and `Time`, since `TC57CIM.yml` contains date-like scalars.
- scala-yaml's `load` decodes to `Any` through `YamlDecoder`, which has not been optimised yet.

## Prerequisites

sbt and a JDK (JVM), the Scala Native toolchain plus the SMH build (Native), `python3`, `node`/`npm`,
`go`, `cargo`, a C compiler with libyaml (`brew install libyaml` / `apt install libyaml-dev`), `ruby`,
and the .NET SDK. Python and Node packages are installed on first run into `compare/python/.venv` and
`compare/node/node_modules`.
