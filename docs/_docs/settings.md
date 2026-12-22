Parsing and printing take their options as implicit parameters with defaults, so nothing has to be passed to get the defaults.

## Parsing

`ParseSettings` is a parameter of `parseYaml`, `parseManyYamls`, `decodeYaml`, `decodeManyYamls`, `as` and `asMany`.

```scala
import org.virtuslab.yaml.*

given ParseSettings = ParseSettings.default.withComments(true).withMaxNestingDepth(200)

parseYaml("a: 1 # one")
```

| Option | Default | Alternatives |
|---|---|---|
| `withDuplicateKeys` | `DuplicateKeys.Error`: the same key twice in a mapping is an error | `KeepLast` |
| `withMultipleDocuments` | `MultipleDocuments.Error`: `parseYaml` reads one document (use `parseManyYamls` for more) | `KeepFirst`, `KeepLast` |
| `withMergeKeys` | on: `<<: *defaults` adds the entries of another mapping | off: `<<` is an ordinary key |
| `withComments` | off | on: nodes keep their comments and blank lines, and `asYaml` writes them back |
| `withMaxNestingDepth` | 50 open collections | any limit |
| `withMaxAliasesForCollections` | 50 aliases to sequences or mappings in a document | any limit |

An input without a document (empty, or only comments) is a null node for `parseYaml`, so `"".as[Option[Int]]` is `Right(None)`. `parseManyYamls` returns `Nil` for it.

Documents are read as YAML 1.2. A `%YAML 1.x` directive is accepted for every `x`, without a warning for versions after 1.2. Another major version is an error.

## Printing

`PrintSettings` is a parameter of `asYaml`.

| Option | Default | Alternatives |
|---|---|---|
| `withSourceStyle` | on: a parsed node is written in the style of its source | off: block style with plain or double-quoted scalars, no comments, no `---` |

```scala
import org.virtuslab.yaml.*

val node = parseYaml("a: [1, 'x']").toOption.get

node.asYaml
// a: [1, 'x']

node.asYaml(using PrintSettings.default.withSourceStyle(false))
// a:
//   - 1
//   - x
```

Nodes and values built in code have no source style, so they are written the same way with both.
