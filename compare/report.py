"""Turns the output of compare/run.sh into a Markdown report.

Usage: python3 compare/report.py <run dir>
Reads <run dir>/*.jsonl (the harnesses' JSON lines) and <run dir>/jmh-*.json (JMH on the JVM, SMH
on Scala Native), and prints one table per level plus a summary against scala-yaml on the JVM.
"""
import glob
import json
import math
import os
import sys

FILES = ["cgmes-core.yml", "cgmes-dynamics.yml", "TC57CIM.yml", "docker-compose.yaml", "geo.yaml"]
LEVELS = ["events", "tree", "load"]
BASE = ("scala-yaml", "jvm")  # the row the others are compared with

# JMH method names and SMH (Scala Native) benchmark names, mapped to (implementation, level)
JMH_IMPLS = {"scalayaml": "scala-yaml", "snakeyaml": "snakeyaml", "snakeyamlengine": "snakeyaml-engine",
             "jackson": "jackson-yaml"}
NATIVE_LEVELS = {"fromStringToEvents": "events", "fromStringToNode": "tree"}


def load(run_dir):
    results, checks, errors, versions = {}, {}, [], {}
    for path in glob.glob(os.path.join(run_dir, "*.jsonl")):
        with open(path) as fh:
            for line in fh:
                line = line.strip()
                if not line.startswith("{"):
                    continue
                r = json.loads(line)
                if r.get("record") == "check":
                    checks.setdefault(r["file"], {})[r["impl"]] = r["events"]
                elif r.get("record") == "error":
                    errors.append(r)
                elif r.get("record") == "result":
                    key = (r["impl"], r["lang"])
                    results[(key, r["level"], r["file"])] = r["ops_s"]
                    versions[key] = r.get("version", "?")
    for path in glob.glob(os.path.join(run_dir, "jmh-*.json")):
        native = "native" in os.path.basename(path)
        with open(path) as fh:
            data = json.load(fh)
        for b in data:
            cls, method = b["benchmark"].split(".")[-2:]
            params = b.get("params", {})
            file = params.get("file") or params.get("name")
            if native:
                if method not in NATIVE_LEVELS:
                    continue
                key, level = ("scala-yaml", "native"), NATIVE_LEVELS[method]
            else:
                impl, level = method.rsplit("_", 1)
                key = (JMH_IMPLS.get(impl, impl), "jvm")
            results[(key, level, file)] = b["primaryMetric"]["score"]
            versions.setdefault(key, "")
    return results, checks, errors, versions


def fmt(v):
    if v is None:
        return "-"
    if v >= 100:
        return f"{v:,.0f}"
    if v >= 10:
        return f"{v:.1f}"
    return f"{v:.2f}"


def main():
    run_dir = sys.argv[1]
    results, checks, errors, versions = load(run_dir)
    impls = sorted({k for (k, _, _) in results}, key=lambda k: (k != BASE, k[0] != "scala-yaml", k[1], k[0]))
    out = [f"# YAML libraries compared ({os.path.basename(os.path.normpath(run_dir))})", ""]
    out.append("Throughput in parses per second (higher is better); `x` is the ratio to scala-yaml on the JVM.")
    out.append("")

    summary = {}
    for level in LEVELS:
        rows = [k for k in impls if any((k, level, f) in results for f in FILES)]
        if not rows:
            continue
        out += [f"## {level}", "", "| Implementation | " + " | ".join(FILES) + " | geo. mean x |",
                "|---|" + "---:|" * (len(FILES) + 1)]
        for k in rows:
            cells, ratios = [], []
            for f in FILES:
                v, base = results.get((k, level, f)), results.get((BASE, level, f))
                if v is not None and base:
                    ratios.append(v / base)
                    cells.append(f"{fmt(v)} ({v / base:.2f}x)" if k != BASE else fmt(v))
                else:
                    cells.append(fmt(v))
            gm = math.exp(sum(map(math.log, ratios)) / len(ratios)) if ratios else None
            if gm is not None:
                summary.setdefault(k, {})[level] = (gm, len(ratios))
            name = f"{k[0]} ({k[1]}{', ' + versions[k] if versions.get(k) else ''})"
            out.append(f"| {name} | " + " | ".join(cells) + f" | {'-' if gm is None else f'{gm:.2f}x'} |")
        out.append("")

    out += ["## Summary: geometric mean of the ratio to scala-yaml (JVM) over the files", "",
            "| Implementation | " + " | ".join(LEVELS) + " |", "|---|" + "---:|" * len(LEVELS)]
    for k in impls:
        cells = []
        for level in LEVELS:
            s = summary.get(k, {}).get(level)
            cells.append("-" if s is None else f"{s[0]:.2f}x" + ("" if s[1] == len(FILES) else f" ({s[1]} files)"))
        out.append(f"| {k[0]} ({k[1]}) | " + " | ".join(cells) + " |")
    out.append("")

    out += ["## Checks", ""]
    bad = [f"{f}: " + ", ".join(f"{i}={n}" for i, n in sorted(c.items()))
           for f, c in checks.items() if len(set(c.values())) > 1]
    out.append("Event counts differ: " + "; ".join(bad) if bad else
               f"Every implementation with an event API saw the same number of events in every file "
               f"({', '.join(f'{f}: {next(iter(c.values()))}' for f, c in checks.items())}).")
    for e in errors:
        out.append(f"- error: {e.get('impl')} ({e.get('lang')}) {e.get('level')} {e.get('file')}: {e.get('error', '')}")
    print("\n".join(out))


if __name__ == "__main__":
    main()
