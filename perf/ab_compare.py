#!/usr/bin/env python3
"""Summarise a perf/ab.sh run: A-<round>.json and B-<round>.json (JMH or SMH JSON) in one directory.

Per benchmark and parameters: mean ops/s of each side, B's delta, B/op of each side, and the
verdict: "B faster" when every B run beat every A run, "B slower" when every B run lost to every A
run, "overlap" otherwise.
"""
import glob
import json
import os
import statistics
import sys
from collections import defaultdict


def load(directory, side):
    runs = defaultdict(list)
    alloc = defaultdict(list)
    for path in sorted(glob.glob(os.path.join(directory, f"{side}-*.json"))):
        for r in json.load(open(path)):
            key = (r["benchmark"].rsplit(".", 2)[-2] + "." + r["benchmark"].rsplit(".", 1)[-1],
                   ",".join(f"{k}={v}" for k, v in sorted((r.get("params") or {}).items())))
            runs[key].append(r["primaryMetric"]["score"])
            norm = (r.get("secondaryMetrics") or {}).get("gc.alloc.rate.norm")
            if norm:
                alloc[key].append(norm["score"])
    return runs, alloc


def main():
    d = sys.argv[1]
    a, aa = load(d, "A")
    b, ba = load(d, "B")
    print(f"{'benchmark':32} {'params':24} {'A ops/s':>10} {'B ops/s':>10} {'delta':>8} {'A B/op':>11} {'B B/op':>11} {'dB/op':>7}  verdict")
    for key in sorted(set(a) & set(b)):
        ma, mb = statistics.mean(a[key]), statistics.mean(b[key])
        if min(b[key]) > max(a[key]):
            verdict = "B faster"
        elif max(b[key]) < min(a[key]):
            verdict = "B slower"
        else:
            verdict = "overlap"
        ala = statistics.mean(aa[key]) if aa.get(key) else float("nan")
        alb = statistics.mean(ba[key]) if ba.get(key) else float("nan")
        print(f"{key[0]:32} {key[1]:24} {ma:10.2f} {mb:10.2f} {100 * (mb / ma - 1):+7.2f}% "
              f"{ala:11.0f} {alb:11.0f} {100 * (alb / ala - 1):+6.2f}%  {verdict} "
              f"(A {[round(x, 1) for x in a[key]]} B {[round(x, 1) for x in b[key]]})")


if __name__ == "__main__":
    main()
