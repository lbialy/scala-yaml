# Psych (Ruby's standard YAML library, on libyaml) on the compare inputs.
# Usage: ruby bench.rb <inputs dir> [warmup s] [iterations] [iteration s]
# Prints one JSON line per level and file (see ../README.md).
require 'psych'
require 'json'
require 'date'

FILES = %w[cgmes-core.yml cgmes-dynamics.yml TC57CIM.yml docker-compose.yaml geo.yaml]

class Counter < Psych::Handler
  attr_reader :n
  def initialize; @n = 0; end
  %i[start_stream end_stream start_document end_document alias scalar start_sequence end_sequence
     start_mapping end_mapping].each { |m| define_method(m) { |*| @n += 1 } }
end

LEVELS = {
  'events' => ->(s) { c = Counter.new; Psych::Parser.new(c).parse(s); c.n },
  'tree' => ->(s) { Psych.parse_stream(s) },
  'load' => ->(s) { Psych.safe_load(s, aliases: true, permitted_classes: [Date, Time]) },
}

def now = Process.clock_gettime(Process::CLOCK_MONOTONIC)

def measure(fn, s, warmup, iters, iter_time)
  stop = now + warmup
  loop { fn.(s); break if now >= stop }
  Array.new(iters) do
    start = now
    n = 0
    elapsed = 0
    loop { fn.(s); n += 1; elapsed = now - start; break if elapsed >= iter_time }
    n / elapsed
  end
end

root, warmup, iters, iter_time = ARGV[0], (ARGV[1] || 3).to_f, (ARGV[2] || 5).to_i, (ARGV[3] || 1).to_f
FILES.each do |f|
  s = File.read(f.end_with?('.yml') ? File.join(root, 'linkml', f) : File.join(root, f), encoding: 'UTF-8')
  puts({ record: 'check', impl: 'psych', file: f, events: LEVELS['events'].(s) }.to_json)
  LEVELS.each do |level, fn|
    rec = { record: 'result', lang: 'ruby', impl: 'psych', version: Psych::VERSION, level: level, file: f }
    begin
      rates = measure(fn, s, warmup, iters, iter_time)
      rec.merge!(ops_s: rates.sum / rates.size, iters: rates)
    rescue StandardError => e
      rec.merge!(record: 'error', error: e.message[0, 200])
    end
    puts rec.to_json
    $stdout.flush
  end
end
