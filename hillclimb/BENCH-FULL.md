# Full benchmarks of the round 3 code

A = `1778aced` (before batch 1), B = the round 3 code (`core/` of `19d4dc1`, E8), measured on 2026-12-23 on the box of
`hillclimb/LOG.md` (8 vCPU EPYC-Milan, Temurin 21.0.13.1, Scala Native 0.5.14).

| Class (geometric mean) | JVM | JVM B/op | Native | Native B/op |
|---|---|---|---|---|
| CorpusBench | +71.31% | -41.61% | +74.83% | -37.97% |
| ParsingBench | +41.02% | -34.19% | +44.60% | -31.78% |
| ComposeBench | +29.77% | -43.32% | +95.61% | -33.15% |

`CorpusBench` is the score of the hill climb. The full gate: **GATE PASS (5201s)**.

## Commands and settings

```
perf/ab.sh --platform jvm    --ref 1778aced --rounds 1 --bench 'CorpusBench|ParsingBench|ComposeBench' --jmh "-prof gc"
perf/ab.sh --platform native --ref 1778aced --rounds 1 --bench 'CorpusBench|ParsingBench|ComposeBench' --jmh "-prof gc"
perf/gate.sh --profile full
```

`ab.sh` forced nothing shorter: the result files record 5 forks, 10 x 1 s warmup and 10 x 1 s measurement for every
benchmark on both platforms. The runs took 54 minutes (JVM) and 52 minutes (Native).

There is one round, so the verdict of `ab_compare.py` would compare a single number per side. The verdict here uses the
means of the 5 forks: "B faster" when every fork of B beat every fork of A. The spread is fastest fork / slowest fork - 1.
All forks of A ran before those of B, so a slow drift of the box would not cancel out as it does over several rounds.

## JVM

| Benchmark | Input | A ops/s | B ops/s | Delta | A B/op | B B/op | dB/op | Verdict (fork spread A / B) |
|---|---|---|---|---|---|---|---|---|
| CorpusBench.Events | TC57CIM.yml | 36.58 | 61.70 | +68.65% | 79,785,829 | 46,117,914 | -42.20% | B faster (spread 2.4% / 12.9%) |
| CorpusBench.Events | cgmes-core.yml | 636.81 | 1117.83 | +75.54% | 4,926,265 | 2,915,836 | -40.81% | B faster (spread 3.0% / 8.5%) |
| CorpusBench.Events | cgmes-dynamics.yml | 151.21 | 215.61 | +42.59% | 21,923,415 | 12,810,324 | -41.57% | overlap (spread 14.6% / 119.6%) |
| CorpusBench.Node | TC57CIM.yml | 21.70 | 40.58 | +87.01% | 95,484,904 | 54,831,508 | -42.58% | B faster (spread 7.3% / 7.0%) |
| CorpusBench.Node | cgmes-core.yml | 509.38 | 848.05 | +66.49% | 5,761,873 | 3,477,169 | -39.65% | B faster (spread 4.8% / 5.5%) |
| CorpusBench.Node | cgmes-dynamics.yml | 88.69 | 170.58 | +92.33% | 26,461,719 | 15,141,673 | -42.78% | B faster (spread 14.8% / 18.5%) |
| ParsingBench.Events | docker-compose.yaml | 34283.08 | 54615.72 | +59.31% | 101,394 | 63,832 | -37.05% | B faster (spread 8.2% / 8.4%) |
| ParsingBench.Events | geo.yaml | 4499.12 | 6483.38 | +44.10% | 685,357 | 479,481 | -30.04% | B faster (spread 1.2% / 8.3%) |
| ParsingBench.Node | docker-compose.yaml | 30079.79 | 42876.30 | +42.54% | 124,410 | 79,352 | -36.22% | B faster (spread 5.9% / 3.1%) |
| ParsingBench.Node | geo.yaml | 2604.35 | 4017.35 | +54.26% | 1,702,095 | 856,298 | -49.69% | B faster (spread 2.4% / 7.8%) |
| ParsingBench.Struct | docker-compose.yaml | 23610.22 | 28338.28 | +20.03% | 155,981 | 119,051 | -23.68% | B faster (spread 1.9% / 1.3%) |
| ParsingBench.Struct | geo.yaml | 1521.33 | 1974.78 | +29.81% | 3,448,277 | 2,596,347 | -24.71% | B faster (spread 3.7% / 3.3%) |
| ComposeBench.fromEventsToNode | TC57CIM.yml | 122.87 | 220.05 | +79.09% | 15,698,956 | 8,662,443 | -44.82% | B faster (spread 4.1% / 20.0%) |
| ComposeBench.fromEventsToNode | cgmes-core.yml | 5255.62 | 5597.85 | +6.51% | 890,417 | 560,257 | -37.08% | overlap (spread 15.9% / 3.5%) |
| ComposeBench.fromEventsToNode | cgmes-dynamics.yml | 1005.02 | 1151.30 | +14.56% | 4,445,726 | 2,331,325 | -47.56% | B faster (spread 6.6% / 3.9%) |

## Scala Native

| Benchmark | Input | A ops/s | B ops/s | Delta | A B/op | B B/op | dB/op | Verdict (fork spread A / B) |
|---|---|---|---|---|---|---|---|---|
| CorpusBench.Events | TC57CIM.yml | 22.26 | 35.15 | +57.91% | 85,605,021 | 51,970,823 | -39.29% | B faster (spread 0.7% / 12.7%) |
| CorpusBench.Events | cgmes-core.yml | 364.60 | 604.77 | +65.87% | 5,326,148 | 3,315,602 | -37.75% | B faster (spread 0.8% / 1.5%) |
| CorpusBench.Events | cgmes-dynamics.yml | 78.84 | 146.87 | +86.29% | 23,515,922 | 14,490,650 | -38.38% | B faster (spread 5.7% / 2.1%) |
| CorpusBench.Node | TC57CIM.yml | 13.21 | 24.38 | +84.58% | 106,310,950 | 65,519,736 | -38.37% | B faster (spread 3.3% / 2.1%) |
| CorpusBench.Node | cgmes-core.yml | 285.10 | 473.38 | +66.04% | 6,544,757 | 4,188,675 | -36.00% | B faster (spread 7.9% / 4.0%) |
| CorpusBench.Node | cgmes-dynamics.yml | 52.23 | 99.74 | +90.97% | 29,266,698 | 18,155,614 | -37.96% | B faster (spread 11.4% / 4.0%) |
| ParsingBench.Events | docker-compose.yaml | 19430.55 | 31514.90 | +62.19% | 118,192 | 75,280 | -36.31% | B faster (spread 1.8% / 6.8%) |
| ParsingBench.Events | geo.yaml | 2447.13 | 3758.80 | +53.60% | 843,201 | 568,640 | -32.56% | B faster (spread 5.1% / 2.1%) |
| ParsingBench.Node | docker-compose.yaml | 16423.54 | 24026.38 | +46.29% | 147,904 | 98,592 | -33.34% | B faster (spread 5.2% / 2.6%) |
| ParsingBench.Node | geo.yaml | 1230.40 | 2210.19 | +79.63% | 1,962,913 | 1,024,961 | -47.78% | B faster (spread 2.3% / 4.1%) |
| ParsingBench.Struct | docker-compose.yaml | 11570.90 | 14221.65 | +22.91% | 199,296 | 154,576 | -22.44% | B faster (spread 2.4% / 5.4%) |
| ParsingBench.Struct | geo.yaml | 365.44 | 415.09 | +13.59% | 6,839,533 | 5,944,951 | -13.08% | B faster (spread 3.4% / 2.5%) |
| ComposeBench.fromEventsToNode | TC57CIM.yml | 36.95 | 75.86 | +105.31% | 20,705,909 | 13,548,914 | -34.56% | B faster (spread 5.6% / 7.2%) |
| ComposeBench.fromEventsToNode | cgmes-core.yml | 1964.52 | 2528.65 | +28.72% | 1,218,593 | 873,073 | -28.35% | B faster (spread 17.5% / 2.2%) |
| ComposeBench.fromEventsToNode | cgmes-dynamics.yml | 148.23 | 419.82 | +183.23% | 5,750,762 | 3,664,963 | -36.27% | B faster (spread 20.8% / 15.5%) |

## What looks odd

- Nothing got slower, on either platform, and every benchmark allocates less.
- **JVM events cgmes-dynamics: one of the five forks of B ran at half speed**, 114 ops/s where the others had 228 to 251,
  and it did so in all ten of its iterations. That is why its delta is only +42.59%; the mean of the other four forks is
  +59%. A speed that is wrong from the start and stays constant points to how the JIT compiled the code in that run, not
  to a disturbance of the box. The cause is not known yet and is the first thing to look at in part 2: the
  short runs of the experiments have one fork per round and can miss it, or be misled by it. No fork of A did this.
- **JVM ComposeBench cgmes-core gained 6.5%**, much less than the other two files (+15%, +79%), and its forks overlap: A
  varies by 16% from fork to fork. The composer was hardly changed in round 3 (it gained from smaller events and ranges).
- **`fromStringToStruct` gained least of the ParsingBench methods** (+14% to +30%): most of that time is decoding, which
  this round did not touch. On Native geo.yaml, building the nodes takes under a fifth of the time to the struct.
- Native ComposeBench cgmes-dynamics (+183%) and TC57CIM (+105%) gained more than their share. The composer
  itself barely changed, and A allocates more and keeps larger events alive while it composes, so garbage collection is a
  guess at the reason; it was not profiled.

## Gate, full profile

### PASS

Profile: `full`
Baseline: `0a893616aa330ae024cbaf551942856ce5c5e5d0`
Candidate: `56c6b50b39751938ac77833e1b7fc29657033d10`
Wall time: 5201.0s
JDK:

```
openjdk version "21.0.13.1" 2026-11-17 LTS
OpenJDK Runtime Environment Temurin-21.0.13.1+2 (build 21.0.13.1+2-LTS)
OpenJDK 64-Bit Server VM Temurin-21.0.13.1+2 (build 21.0.13.1+2-LTS, mixed mode, sharing)
```

| Benchmark | File | Metric | Baseline | Candidate | Delta | Result |
|---|---|---|---:|---:|---:|---|
| CorpusBench.fromStringToEvents | cgmes-core.yml | B/op | 4,732,408.6 | 2,915,835.7 | -38.39% | PASS |
| CorpusBench.fromStringToEvents | cgmes-core.yml | throughput | 676.67 | 1,096.4 | +62.04% | PASS |
| CorpusBench.fromStringToEvents | cgmes-dynamics.yml | B/op | 20,998,956.1 | 12,810,318.8 | -39.00% | PASS |
| CorpusBench.fromStringToEvents | cgmes-dynamics.yml | throughput | 161.60 | 240.87 | +49.05% | PASS |
| CorpusBench.fromStringToEvents | TC57CIM.yml | B/op | 75,874,030.3 | 46,143,467.8 | -39.18% | PASS |
| CorpusBench.fromStringToEvents | TC57CIM.yml | throughput | 39.22 | 60.95 | +55.39% | PASS |
| CorpusBench.fromStringToEvents | TC57CIM.yml / cgmes-core.yml | scaling | 1.1394 | 1.1882 | +4.28% | PASS |
| CorpusBench.fromStringToNode | cgmes-core.yml | B/op | 5,292,637.1 | 3,474,922.1 | -34.34% | PASS |
| CorpusBench.fromStringToNode | cgmes-core.yml | throughput | 534.36 | 852.38 | +59.51% | PASS |
| CorpusBench.fromStringToNode | cgmes-dynamics.yml | B/op | 23,330,325.4 | 15,136,355.4 | -35.12% | PASS |
| CorpusBench.fromStringToNode | cgmes-dynamics.yml | throughput | 94.84 | 166.18 | +75.22% | PASS |
| CorpusBench.fromStringToNode | TC57CIM.yml | B/op | 84,413,849.2 | 54,822,995.2 | -35.05% | PASS |
| CorpusBench.fromStringToNode | TC57CIM.yml | throughput | 23.76 | 39.35 | +65.62% | PASS |
| CorpusBench.fromStringToNode | TC57CIM.yml / cgmes-core.yml | scaling | 1.4854 | 1.4306 | -3.69% | PASS |
| ParsingBench.fromStringToEvents | docker-compose.yaml | B/op | 97,989.0 | 63,832.1 | -34.86% | PASS |
| ParsingBench.fromStringToEvents | docker-compose.yaml | throughput | 35,046.5 | 54,442.3 | +55.34% | PASS |
| ParsingBench.fromStringToEvents | geo.yaml | B/op | 701,274.3 | 479,480.9 | -31.63% | PASS |
| ParsingBench.fromStringToEvents | geo.yaml | throughput | 4,566.9 | 6,529.1 | +42.97% | PASS |
| ParsingBench.fromStringToNode | docker-compose.yaml | B/op | 113,638.6 | 79,352.1 | -30.17% | PASS |
| ParsingBench.fromStringToNode | docker-compose.yaml | throughput | 29,829.3 | 42,132.3 | +41.24% | PASS |
| ParsingBench.fromStringToNode | geo.yaml | B/op | 1,078,090.7 | 856,298.4 | -20.57% | PASS |
| ParsingBench.fromStringToNode | geo.yaml | throughput | 3,117.9 | 4,050.3 | +29.91% | PASS |
| ParsingBench.fromStringToStruct | docker-compose.yaml | B/op | 145,313.9 | 119,130.6 | -18.02% | PASS |
| ParsingBench.fromStringToStruct | docker-compose.yaml | throughput | 23,005.8 | 27,982.9 | +21.63% | PASS |
| ParsingBench.fromStringToStruct | geo.yaml | B/op | 2,818,244.0 | 2,596,347.6 | -7.87% | PASS |
| ParsingBench.fromStringToStruct | geo.yaml | throughput | 1,703.2 | 1,939.6 | +13.88% | PASS |

B/op fails when candidate > baseline × (1 + t). Throughput fails when the mean is below baseline × (1 − t) and both candidate runs are slower than both baseline runs. Scaling fails when the TC57CIM.yml / cgmes-core.yml ns-per-byte ratio exceeds the baseline ratio × (1 + t).

