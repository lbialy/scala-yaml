// gopkg.in/yaml.v3 and goccy/go-yaml on the compare inputs. Neither has a public event API.
// Usage: go run . <inputs dir> [warmup s] [iterations] [iteration s]
// Prints one JSON line per implementation, level and file (see ../README.md).
package main

import (
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"runtime/debug"
	"strconv"
	"strings"
	"time"

	goccy "github.com/goccy/go-yaml"
	goccyparser "github.com/goccy/go-yaml/parser"
	yamlv3 "gopkg.in/yaml.v3"
)

var files = []string{"cgmes-core.yml", "cgmes-dynamics.yml", "TC57CIM.yml", "docker-compose.yaml", "geo.yaml"}

type level struct {
	name string
	fn   func([]byte) error
}

type impl struct {
	name, module string
	levels       []level
}

var impls = []impl{
	{"go-yaml.v3", "gopkg.in/yaml.v3", []level{
		{"tree", func(b []byte) error { var n yamlv3.Node; return yamlv3.Unmarshal(b, &n) }},
		{"load", func(b []byte) error { var v any; return yamlv3.Unmarshal(b, &v) }},
	}},
	{"goccy-go-yaml", "github.com/goccy/go-yaml", []level{
		{"tree", func(b []byte) error { _, err := goccyparser.ParseBytes(b, 0); return err }},
		{"load", func(b []byte) error { var v any; return goccy.Unmarshal(b, &v) }},
	}},
}

func version(module string) string {
	if info, ok := debug.ReadBuildInfo(); ok {
		for _, d := range info.Deps {
			if d.Path == module {
				return d.Version
			}
		}
	}
	return "?"
}

func measure(fn func([]byte) error, b []byte, warmup float64, iters int, iterTime float64) ([]float64, error) {
	end := time.Now().Add(time.Duration(warmup * float64(time.Second)))
	for {
		if err := fn(b); err != nil {
			return nil, err
		}
		if !time.Now().Before(end) {
			break
		}
	}
	rates := make([]float64, 0, iters)
	for i := 0; i < iters; i++ {
		start := time.Now()
		n := 0
		var elapsed float64
		for {
			fn(b)
			n++
			elapsed = time.Since(start).Seconds()
			if elapsed >= iterTime {
				break
			}
		}
		rates = append(rates, float64(n)/elapsed)
	}
	return rates, nil
}

func arg(i int, def float64) float64 {
	if len(os.Args) > i {
		if v, err := strconv.ParseFloat(os.Args[i], 64); err == nil {
			return v
		}
	}
	return def
}

func main() {
	root := os.Args[1]
	warmup, iters, iterTime := arg(2, 3), int(arg(3, 5)), arg(4, 1)
	only := os.Getenv("COMPARE_ONLY")
	for _, f := range files {
		path := filepath.Join(root, f)
		if strings.HasSuffix(f, ".yml") {
			path = filepath.Join(root, "linkml", f)
		}
		b, err := os.ReadFile(path)
		if err != nil {
			panic(err)
		}
		for _, im := range impls {
			if only != "" && !strings.Contains(im.name, only) {
				continue
			}
			for _, l := range im.levels {
				rates, err := measure(l.fn, b, warmup, iters, iterTime)
				rec := map[string]any{"record": "result", "lang": "go", "impl": im.name, "version": version(im.module),
					"level": l.name, "file": f}
				if err != nil {
					rec["record"] = "error"
					rec["error"] = err.Error()
				} else {
					sum := 0.0
					for _, r := range rates {
						sum += r
					}
					rec["ops_s"] = sum / float64(len(rates))
					rec["iters"] = rates
				}
				out, _ := json.Marshal(rec)
				fmt.Println(string(out))
			}
		}
	}
}
