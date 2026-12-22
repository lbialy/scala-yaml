#!/usr/bin/env python3
"""Platform score (geometric mean of the CorpusBench throughput ratios B/A) of perf/ab.sh output directories."""
import math
import os
import sys

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "perf"))
sys.dont_write_bytecode = True
from ab_compare import load  # noqa: E402

for d in sys.argv[1:]:
    a, aa = load(d, "A")
    b, ba = load(d, "B")
    mean = lambda xs: sum(xs) / len(xs)
    keys = sorted(k for k in a if k in b)
    ratios = {k: mean(b[k]) / mean(a[k]) for k in keys}
    corpus = [r for k, r in ratios.items() if k[0].startswith("CorpusBench")] or list(ratios.values())
    score = math.exp(sum(map(math.log, corpus)) / len(corpus))
    print(f"{os.path.basename(os.path.normpath(d))}: score {100 * (score - 1):+.2f}%")
    # one comparison per round shows how stable the score is
    rounds = min(len(v) for v in list(a.values()) + list(b.values()))
    per = []
    for i in range(rounds):
        rs = [b[k][i] / a[k][i] for k in keys if k[0].startswith("CorpusBench")]
        if rs:
            per.append(100 * (math.exp(sum(map(math.log, rs)) / len(rs)) - 1))
    print("  per round: " + ", ".join(f"{p:+.2f}%" for p in per))
    for k in keys:
        lo, hi = min(b[k]) > max(a[k]), max(b[k]) < min(a[k])
        verdict = "B faster" if lo else "B slower" if hi else "overlap"
        al = mean(ba[k]) / mean(aa[k]) - 1 if aa.get(k) and ba.get(k) else float("nan")
        name = k[0].split(".")[-1].replace("fromStringTo", "").lower()
        print(f"  {name:8} {k[1].replace('name=', ''):20} {100 * (ratios[k] - 1):+7.2f}% {verdict:9} B/op {100 * al:+6.2f}%")
