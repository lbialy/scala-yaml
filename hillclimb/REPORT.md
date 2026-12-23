# Round 3 report: performance hill climb

Stopped on 2026-12-23 at the maintainer's request (`~/inbox/STOP`), not for lack of ideas.

**Result:** at the last measurement against the old scores (`1778aced`), after E7, the branch was **67.7% faster on the JVM and 76.5% faster on Native**, and allocated 36-43% less. E8 was accepted after that. It added 7.8% on the JVM and 3.4% on Native against the commit before it, but the total was not measured again.

11 experiments: 7 accepted, 4 rejected. The final code is `19d4dc1` (E8) on `perf/hill-climb`; later commits only add logs, patches and this report.

## What was not done

- The final gate and the 3-round measurement against the targets: skipped as instructed. The gate last passed after E7, so **E8 has not been through the gate**.
- `ParsingBench` and `ComposeBench`: **never measured**, neither at the start nor at the end, although the brief asks for both. To get them, compare `5986e81` or `1778aced` with the branch.
- E12 to E21 are written but not measured (see "Open ideas").

## Checks on the final code

- During E8: `scalafmtCheckAll`, core tests on the JVM (1103) and Native (1060), yaml-test-suite 402/402, `CorpusBenchSuite` 9/9.
- After stopping: Scala 2.13.18 (1019 tests) and Scala.js (976 tests) pass.
- A differential fuzzer compared events, nodes and error messages with `5986e81` (E1): 1.5 million inputs for E8, no differences. The fuzzer is not in the repository.

## Accepted

The score is the geometric mean of the six `CorpusBench` throughput ratios against the previous commit, over 3 rounds. Comparing identical code gave -0.9% on the JVM and -2.4% on Native, so Native scores of about 2.5% or less mean little by themselves.

| Experiment | Commit | JVM | Native |
|---|---|---|---|
| E1 skip runs of indentation spaces at once | 5986e81 | -0.27% | +7.48% |
| E2 split the input into lines only when an error message needs them | 9957e88 | +12.85% | +10.35% |
| E3 store the positions of a range as numbers in one object | 1141f80 | +6.08% | +13.56% |
| E4 cut single-line plain scalars out of the input without a builder | e14c047 | +14.26% | +9.11% |
| E6 number the parser productions, no tuple per node | 2ea6f47 | +11.08% | +7.60% |
| E7 a plain array queue for the scanner's tokens | 43de161 | +2.79% | +3.44% |
| E8 copy runs of characters in quoted scalars | 19d4dc1 | +7.81% | +3.40% |

## Position against the targets

Against `1778aced`, at E7 (`43de161`), 2 rounds. All twelve results were clearly faster.

| Benchmark | JVM | JVM B/op | Native | Native B/op |
|---|---|---|---|---|
| events cgmes-core | +74.25% | -38.93% | +71.74% | -37.77% |
| events cgmes-dynamics | +60.22% | -41.54% | +87.75% | -38.26% |
| events TC57CIM | +53.36% | -41.96% | +56.55% | -39.05% |
| node cgmes-core | +58.56% | -37.13% | +67.52% | -36.01% |
| node cgmes-dynamics | +83.50% | -42.55% | +90.71% | -37.87% |
| node TC57CIM | +78.74% | -42.43% | +87.49% | -38.18% |
| **score** | **+67.73%** | | **+76.50%** | |

At E1 the scores were already +10.65% (JVM) and +11.39% (Native): the deficit seen on Apple Silicon does not show on this box (AMD EPYC). It is worth repeating the comparison on Apple Silicon.

## Rejected

Patches are in `hillclimb/rejected/`.

| Experiment | JVM | Native | Why |
|---|---|---|---|
| E5 plain scalars in one loop with a local cursor | -1.72% | -4.75% | slower on both |
| E9 split `scanTokens` into a method per kind of token (5 rounds) | +2.55% | -1.03% | below the Native limit of -0.5% |
| E10 one range for the key and the value token (5 rounds) | +2.15% | +4.07% | Native events cgmes-dynamics 5.74% slower, in spite of 5-6% less allocation everywhere |
| E11 no allocation for a valid escape sequence | -0.40% | +0.56% | no clear gain |

## Public API

`Range` (E3) is no longer a case class. Construction, `apply`, `new`, `unapply`, `copy`, `equals`, `hashCode`, `toString` and the product methods are still there, so ordinary code compiles unchanged. What is lost: `Mirror.Of[Range]` (derivation for `Range` itself) and using the companion object as a function value. `start` and `end` are now computed by methods. Code compiled against the old class must be recompiled.

## Open ideas

Ready as patches in `hillclimb/open/`. Each one passed the JVM core tests and at least 800,000 fuzz inputs with no differences, as part of a tree that also held the earlier patches and, for some of them, E10 or E11. **None has been benchmarked or tested on Native, Scala.js or 2.13.** E13 to E21 apply in that order to the final code; E12 needs `rejected/E11.patch` first. Run `scalafmtAll` after applying.

- **E15** keep tokens as kinds and positions in arrays, without an object each. The largest change; it also removes the ranges that E10 shared.
- **E14** compose nodes while the events are parsed, instead of building the list first. Parser errors still win over composer errors.
- **E20, E21** reuse the token and event of a repeated short plain scalar. In the corpus files 80-92% of the plain keys are repeats.
- **E16** scan a plain block key together with its `:`. Needs E15.
- **E13** one test for all ordinary characters in a plain scalar (a second form of E5).
- **E17** no `Option` around the range of an event.
- **E18, E19** a quicker duplicate-key check for small mappings, and one shared array for the entries of open mappings.
- **E12** find the next token without the general white space loop.
- Not written: a `ScalarNode` that makes its `pos` option on demand.
