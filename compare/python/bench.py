"""PyYAML (pure Python and its libyaml loader) and ruamel.yaml on the compare inputs.

Usage: .venv/bin/python bench.py <inputs dir> [warmup s] [iterations] [iteration s]
Prints one JSON line per implementation, level and file (see ../README.md).
"""
import json
import os
import sys
import time

import ruamel.yaml
import yaml

FILES = ["cgmes-core.yml", "cgmes-dynamics.yml", "TC57CIM.yml", "docker-compose.yaml", "geo.yaml"]


def count(it):
    n = 0
    for _ in it:
        n += 1
    return n


def ruamel_yaml():
    return ruamel.yaml.YAML(typ="rt", pure=True)


IMPLS = {
    # name: (version, {level: function})
    "pyyaml-pure": (yaml.__version__, {
        "events": lambda s: count(yaml.parse(s, Loader=yaml.SafeLoader)),
        "tree": lambda s: yaml.compose(s, Loader=yaml.SafeLoader),
        "load": lambda s: yaml.load(s, Loader=yaml.SafeLoader),
    }),
    "pyyaml-libyaml": (yaml.__version__, {
        "events": lambda s: count(yaml.parse(s, Loader=yaml.CSafeLoader)),
        "tree": lambda s: yaml.compose(s, Loader=yaml.CSafeLoader),
        "load": lambda s: yaml.load(s, Loader=yaml.CSafeLoader),
    }),
    "ruamel": (ruamel.yaml.__version__, {
        "events": lambda s: count(ruamel_yaml().parse(s)),
        "tree": lambda s: ruamel_yaml().compose(s),
        "load": lambda s: ruamel_yaml().load(s),
    }),
}


def measure(fn, s, warmup, iters, iter_time):
    end = time.perf_counter() + warmup
    while True:
        fn(s)
        if time.perf_counter() >= end:
            break
    rates = []
    for _ in range(iters):
        start = time.perf_counter()
        n = 0
        while True:
            fn(s)
            n += 1
            elapsed = time.perf_counter() - start
            if elapsed >= iter_time:
                break
        rates.append(n / elapsed)
    return rates


def main():
    root = sys.argv[1]
    warmup, iters, iter_time = (float(sys.argv[2]) if len(sys.argv) > 2 else 3.0,
                                int(sys.argv[3]) if len(sys.argv) > 3 else 5,
                                float(sys.argv[4]) if len(sys.argv) > 4 else 1.0)
    only = os.environ.get("COMPARE_ONLY")  # optional substring filter on the implementation name
    for f in FILES:
        path = os.path.join(root, "linkml", f) if f.endswith(".yml") else os.path.join(root, f)
        with open(path, encoding="utf-8") as fh:
            s = fh.read()
        for impl, (version, levels) in IMPLS.items():
            if only and only not in impl:
                continue
            print(json.dumps({"record": "check", "impl": impl, "file": f, "events": levels["events"](s)}), flush=True)
            for level, fn in levels.items():
                rates = measure(fn, s, warmup, iters, iter_time)
                print(json.dumps({"record": "result", "lang": "python", "impl": impl, "version": version,
                                  "level": level, "file": f, "ops_s": sum(rates) / len(rates),
                                  "iters": rates}), flush=True)


if __name__ == "__main__":
    main()
