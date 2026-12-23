import java.lang.reflect.*; import java.net.*; import java.nio.file.*; import java.util.*; import java.util.stream.*; import java.util.concurrent.atomic.*;
/**
 * Differential fuzzing: the events, nodes and errors of two builds of core must print the same,
 * with and without comments and under each policy for several documents and duplicate keys.
 * Inputs are the yaml-test-suite files, mutations of them, and random fragments. Run by fuzz.sh.
 * Arguments: old classes, new classes, test suite, number of inputs, seed.
 */
public class Fuzz {
  static class Side {
    final Object pkg, tk, pi, defs, comm, first, last, firstC; final Method parse, many, make, app, ev; final Class<?> tokT;
    Side(URL cp) throws Exception {
      ClassLoader l = new URLClassLoader(new URL[]{cp}, Fuzz.class.getClassLoader());
      String y = "org.virtuslab.yaml.";
      pkg = mod(l, "org.virtuslab.yaml.package$"); tk = mod(l, y+"internal.load.reader.Tokenizer$"); pi = mod(l, y+"internal.load.parse.ParserImpl$");
      Class<?> st = l.loadClass(y+"ParseSettings");
      Object sm = mod(l, y+"ParseSettings$");
      defs = sm.getClass().getMethod("default").invoke(sm);
      comm = st.getMethod("withComments", boolean.class).invoke(defs, true);
      Class<?> md = l.loadClass(y+"MultipleDocuments"), dk = l.loadClass(y+"DuplicateKeys");
      Method wm = st.getMethod("withMultipleDocuments", md);
      first = wm.invoke(defs, mod(l, y+"MultipleDocuments$KeepFirst$"));
      firstC = wm.invoke(comm, mod(l, y+"MultipleDocuments$KeepFirst$"));
      last = wm.invoke(st.getMethod("withDuplicateKeys", dk).invoke(comm, mod(l, y+"DuplicateKeys$KeepLast$")), mod(l, y+"MultipleDocuments$KeepLast$"));
      parse = pkg.getClass().getMethod("parseYaml", String.class, st);
      many = pkg.getClass().getMethod("parseManyYamls", String.class, st);
      make = tk.getClass().getMethod("make", String.class, boolean.class);
      tokT = l.loadClass(y+"internal.load.reader.Tokenizer");
      app = pi.getClass().getMethod("apply", tokT, st);
      ev = l.loadClass(y+"internal.load.parse.ParserImpl").getMethod("getEvents");
    }
    static Object mod(ClassLoader l, String n) throws Exception { return l.loadClass(n).getField("MODULE$").get(null); }
    String show(Object either) throws Exception {
      Object v = either.getClass().getMethod("value").invoke(either);
      return v instanceof Throwable t ? "ERR " + t.getClass().getName() + " " + t.getMessage() + " " + v : "OK " + v;
    }
    String[] run(String s) throws Exception {
      return new String[]{ show(ev.invoke(app.invoke(pi, make.invoke(tk, s, false), defs))), show(ev.invoke(app.invoke(pi, make.invoke(tk, s, true), comm))),
        show(parse.invoke(pkg, s, defs)), show(many.invoke(pkg, s, comm)),
        show(parse.invoke(pkg, s, comm)), show(parse.invoke(pkg, s, first)), show(parse.invoke(pkg, s, last)), show(parse.invoke(pkg, s, firstC)) };
    }
  }
  static final String[] BITS = {" ","  ","    ","\n","\n\n","\n  ","\n    ","\r\n","\r","\t",":",": ",":\n","- ","-\n","-","? ","?","#"," # c","#c","\"","'","\\","\\\n","\\u00e9","\\n","\\x41","[","]","{","}",",",", ",
    "&a ","*a","*a ","!!str ","!t ","! ","!<x> ","|","|\n",">\n","|-\n",">+\n","|2\n","---","---\n","--- ","...","...\n","%YAML 1.2\n","%TAG !e! x\n","a","b","key","key: v\n","k: ","v1 v2","<<: ","é","\u0085","\u0007","\ud83d\ude00","\ufeff","\u007f","\u00a0",".","~","null","12","@","`","''","\"\"","a: b\n","- a\n","  - a\n","  c: d\n","\n---\n","'a''b'","\"a b\"","x y  z","   \n","\t\n"," \n"};
  static String mutate(String s, Random r, List<String> pool) {
    StringBuilder b = new StringBuilder(s);
    int n = 1 + r.nextInt(5);
    for (int i = 0; i < n; i++) {
      int len = b.length(), p = len == 0 ? 0 : r.nextInt(len + 1);
      switch (r.nextInt(6)) {
        case 0, 1 -> b.insert(p, BITS[r.nextInt(BITS.length)]);
        case 2 -> { int e = Math.min(len, p + 1 + r.nextInt(3)); b.delete(p, e); }
        case 3 -> { int e = Math.min(len, p + r.nextInt(12)); String t = b.substring(p, e); b.insert(len == 0 ? 0 : r.nextInt(len + 1), t); }
        case 4 -> { int e = Math.min(len, p + 1); b.replace(p, e, BITS[r.nextInt(BITS.length)]); }
        default -> { String o = pool.get(r.nextInt(pool.size())); if (r.nextInt(4) == 0 && o.length() < 300) { int a = r.nextInt(o.length() + 1), e = a + r.nextInt(o.length() - a + 1); b.insert(p, o, a, e); } }
      }
    }
    return b.toString();
  }
  static String random(Random r) { StringBuilder b = new StringBuilder(); int n = 1 + r.nextInt(18); for (int i = 0; i < n; i++) b.append(BITS[r.nextInt(BITS.length)]); return b.toString(); }
  public static void main(String[] a) throws Exception {
    URL oldU = Path.of(a[0]).toUri().toURL(), newU = Path.of(a[1]).toUri().toURL(); Path suite = Path.of(a[2]); int count = Integer.parseInt(a[3]); long seed = Long.parseLong(a[4]);
    List<String> pool; try (Stream<Path> w = Files.walk(suite)) { pool = w.filter(p -> p.endsWith("in.yaml") || p.endsWith("out.yaml")).map(p -> { try { return Files.readString(p); } catch (Exception e) { return ""; } }).filter(x -> x.length() < 1500).collect(Collectors.toList()); }
    int T = 8; AtomicInteger bad = new AtomicInteger(), ok = new AtomicInteger(), done = new AtomicInteger(); Thread[] ts = new Thread[T];
    for (int t = 0; t < T; t++) { final int id = t; ts[t] = new Thread(null, () -> { try {
      Side o = new Side(oldU), n = new Side(newU); Random r = new Random(seed * 1000 + id);
      for (int i = 0; i < count / T && bad.get() < 5; i++) {
        String s = i < pool.size() && id == 0 ? pool.get(i) : r.nextInt(4) == 0 ? random(r) : mutate(pool.get(r.nextInt(pool.size())), r, pool);
        // long enough for what only large inputs get, with repeated scalars
        if (r.nextInt(8) == 0) { if (r.nextBoolean()) s = s + "\n" + s; s = s + "\n# " + "p".repeat(4200); }
        String[] x = o.run(s), y = n.run(s); done.incrementAndGet(); if (x[0].startsWith("OK")) ok.incrementAndGet();
        for (int k = 0; k < x.length; k++) if (!x[k].equals(y[k])) { bad.incrementAndGet(); synchronized (Fuzz.class) { System.out.println("DIFF " + k + " input: " + s.replace("\\", "\\\\").replace("\n", "\\n").replace("\r","\\r").replace("\t","\\t") + "\n old " + x[k] + "\n new " + y[k]); } break; }
      } } catch (Throwable e) { e.printStackTrace(); bad.incrementAndGet(); } }, "f" + t, 1 << 26); ts[t].start(); }
    for (Thread t : ts) t.join();
    System.out.println("fuzz: " + done + " inputs, " + ok + " valid, " + bad + " differences"); System.exit(bad.get() == 0 ? 0 : 1);
  }
}
