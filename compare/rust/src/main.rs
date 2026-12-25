//! saphyr (events, tree, load) and yaml_serde (load, the maintained serde_yaml) on the compare inputs.
//! Usage: cargo run --release -- <inputs dir> [warmup s] [iterations] [iteration s]
//! Prints one JSON line per implementation, level and file (see ../README.md).
use std::time::Instant;

use saphyr::{LoadableYamlNode, MarkedYaml, Yaml};
use saphyr_parser::Parser;

const FILES: [&str; 5] = ["cgmes-core.yml", "cgmes-dynamics.yml", "TC57CIM.yml", "docker-compose.yaml", "geo.yaml"];

type Run = fn(&str) -> Result<usize, String>;

fn saphyr_events(s: &str) -> Result<usize, String> {
    let mut n = 0;
    for ev in Parser::new_from_str(s) {
        ev.map_err(|e| e.to_string())?;
        n += 1;
    }
    Ok(n)
}
fn saphyr_tree(s: &str) -> Result<usize, String> {
    MarkedYaml::load_from_str(s).map(|d| d.len()).map_err(|e| e.to_string())
}
fn saphyr_load(s: &str) -> Result<usize, String> {
    Yaml::load_from_str(s).map(|d| d.len()).map_err(|e| e.to_string())
}
fn yaml_serde_load(s: &str) -> Result<usize, String> {
    yaml_serde::from_str::<yaml_serde::Value>(s).map(|_| 1).map_err(|e| e.to_string())
}

fn measure(f: Run, s: &str, warmup: f64, iters: usize, iter_time: f64) -> Result<Vec<f64>, String> {
    let start = Instant::now();
    loop {
        std::hint::black_box(f(std::hint::black_box(s))?);
        if start.elapsed().as_secs_f64() >= warmup {
            break;
        }
    }
    let mut rates = Vec::with_capacity(iters);
    for _ in 0..iters {
        let start = Instant::now();
        let mut n = 0usize;
        let elapsed = loop {
            std::hint::black_box(f(std::hint::black_box(s))?);
            n += 1;
            let e = start.elapsed().as_secs_f64();
            if e >= iter_time {
                break e;
            }
        };
        rates.push(n as f64 / elapsed);
    }
    Ok(rates)
}

fn main() {
    let args: Vec<String> = std::env::args().collect();
    let root = &args[1];
    let num = |i: usize, d: f64| args.get(i).and_then(|v| v.parse().ok()).unwrap_or(d);
    let (warmup, iters, iter_time) = (num(2, 3.0), num(3, 5.0) as usize, num(4, 1.0));
    let only = std::env::var("COMPARE_ONLY").unwrap_or_default();
    let impls: [(&str, &str, Vec<(&str, Run)>); 2] = [
        ("saphyr", "0.4.1", vec![("events", saphyr_events), ("tree", saphyr_tree), ("load", saphyr_load)]),
        ("yaml_serde", "0.10.7", vec![("load", yaml_serde_load)]),
    ];
    for f in FILES {
        let path = if f.ends_with(".yml") { format!("{root}/linkml/{f}") } else { format!("{root}/{f}") };
        let s = std::fs::read_to_string(path).expect("input");
        for (impl_name, version, levels) in &impls {
            if !only.is_empty() && !impl_name.contains(only.as_str()) {
                continue;
            }
            if *impl_name == "saphyr" {
                if let Ok(n) = saphyr_events(&s) {
                    println!(r#"{{"record":"check","impl":"saphyr","file":"{f}","events":{n}}}"#);
                }
            }
            for (level, run) in levels {
                let rec = match measure(*run, &s, warmup, iters, iter_time) {
                    Ok(rates) => serde_json::json!({"record":"result","lang":"rust","impl":impl_name,"version":version,
                        "level":level,"file":f,"ops_s":rates.iter().sum::<f64>() / rates.len() as f64,"iters":rates}),
                    Err(e) => serde_json::json!({"record":"error","lang":"rust","impl":impl_name,"level":level,"file":f,"error":e}),
                };
                println!("{rec}");
            }
        }
    }
}
