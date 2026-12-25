// YamlDotNet on the compare inputs: events (Parser), tree (YamlStream), load (Deserializer to object).
// Usage: dotnet run -c Release -- <inputs dir> [warmup s] [iterations] [iteration s]
// Prints one JSON line per level and file (see ../README.md).
using System.Diagnostics;
using System.Reflection;
using System.Text.Json;
using YamlDotNet.Core;
using YamlDotNet.RepresentationModel;
using YamlDotNet.Serialization;

string[] files = ["cgmes-core.yml", "cgmes-dynamics.yml", "TC57CIM.yml", "docker-compose.yaml", "geo.yaml"];
var root = args[0];
double warmup = args.Length > 1 ? double.Parse(args[1]) : 3;
int iters = args.Length > 2 ? int.Parse(args[2]) : 5;
double iterTime = args.Length > 3 ? double.Parse(args[3]) : 1;
var version = (typeof(Parser).Assembly.GetCustomAttribute<AssemblyInformationalVersionAttribute>()?.InformationalVersion ?? "?").Split('+')[0];
var deserializer = new DeserializerBuilder().Build();

static long Events(string s) {
  var p = new Parser(new StringReader(s));
  long n = 0;
  while (p.MoveNext()) n++;
  return n;
}

var levels = new (string, Func<string, object>)[] {
  ("events", s => Events(s)),
  ("tree", s => { var y = new YamlStream(); y.Load(new StringReader(s)); return y; }),
  ("load", s => deserializer.Deserialize<object>(s)!),
};

double[] Measure(Func<string, object> f, string s) {
  var sw = Stopwatch.StartNew();
  do f(s); while (sw.Elapsed.TotalSeconds < warmup);
  var rates = new double[iters];
  for (int i = 0; i < iters; i++) {
    sw.Restart();
    long n = 0;
    double elapsed;
    do { f(s); n++; elapsed = sw.Elapsed.TotalSeconds; } while (elapsed < iterTime);
    rates[i] = n / elapsed;
  }
  return rates;
}

foreach (var f in files) {
  var s = File.ReadAllText(f.EndsWith(".yml") ? Path.Combine(root, "linkml", f) : Path.Combine(root, f));
  Console.WriteLine(JsonSerializer.Serialize(new { record = "check", impl = "yamldotnet", file = f, events = Events(s) }));
  foreach (var (level, fn) in levels) {
    try {
      var rates = Measure(fn, s);
      Console.WriteLine(JsonSerializer.Serialize(new { record = "result", lang = "dotnet", impl = "yamldotnet", version, level,
        file = f, ops_s = rates.Average(), iters = rates }));
    } catch (Exception e) {
      Console.WriteLine(JsonSerializer.Serialize(new { record = "error", lang = "dotnet", impl = "yamldotnet", level, file = f,
        error = e.Message.Length > 200 ? e.Message[..200] : e.Message }));
    }
  }
}
