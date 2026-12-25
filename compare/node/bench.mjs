// js-yaml and yaml (eemeli) on the compare inputs.
// Usage: node bench.mjs <inputs dir> [warmup s] [iterations] [iteration s]
// Prints one JSON line per implementation, level and file (see ../README.md).
import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import { createRequire } from 'node:module'
import * as jsyaml from 'js-yaml'
import { Parser, parse, parseDocument } from 'yaml'

const require = createRequire(import.meta.url)
const FILES = ['cgmes-core.yml', 'cgmes-dynamics.yml', 'TC57CIM.yml', 'docker-compose.yaml', 'geo.yaml']

const IMPLS = {
  // js-yaml has only a load API. `json: true` lets a later duplicate key win: TC57CIM.yml has the
  // keys 10 and '10' in one mapping, which are one property of a JavaScript object
  'js-yaml': [require('js-yaml/package.json').version, {
    load: s => jsyaml.load(s, { json: true }),
  }],
  // yaml's lowest public level is its CST parser: tokens for whole documents, not events
  'yaml': [require('yaml/package.json').version, {
    events: s => { let n = 0; for (const _ of new Parser().parse(s)) n++; return n },
    tree: s => parseDocument(s, { uniqueKeys: false }),
    load: s => parse(s, { uniqueKeys: false, maxAliasCount: -1 }),
  }],
}

function measure(fn, s, warmup, iters, iterTime) {
  const now = () => performance.now() / 1000
  let end = now() + warmup
  do fn(s); while (now() < end)
  const rates = []
  for (let i = 0; i < iters; i++) {
    const start = now()
    let n = 0, elapsed
    do { fn(s); n++; elapsed = now() - start } while (elapsed < iterTime)
    rates.push(n / elapsed)
  }
  return rates
}

const [root, warmup = '3', iters = '5', iterTime = '1'] = process.argv.slice(2)
const only = process.env.COMPARE_ONLY
for (const f of FILES) {
  const s = readFileSync(f.endsWith('.yml') ? join(root, 'linkml', f) : join(root, f), 'utf8')
  for (const [impl, [version, levels]] of Object.entries(IMPLS)) {
    if (only && !impl.includes(only)) continue
    for (const [level, fn] of Object.entries(levels)) {
      const rates = measure(fn, s, +warmup, +iters, +iterTime)
      console.log(JSON.stringify({ record: 'result', lang: 'node', impl, version, level, file: f,
        ops_s: rates.reduce((a, b) => a + b) / rates.length, iters: rates }))
    }
  }
}
