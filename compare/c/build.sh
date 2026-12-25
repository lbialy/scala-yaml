#!/usr/bin/env bash
# Builds ./bench against libyaml (Homebrew: brew install libyaml; Debian: apt install libyaml-dev).
set -euo pipefail
cd "$(dirname "$0")"
prefix=$( (brew --prefix libyaml 2>/dev/null) || echo /usr)
cc -O3 -march=native -o bench bench.c -I"$prefix/include" -L"$prefix/lib" -lyaml
