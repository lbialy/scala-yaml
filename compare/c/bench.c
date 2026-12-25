/* libyaml on the compare inputs: events (yaml_parser_parse) and tree (yaml_parser_load).
 * Build: see build.sh. Usage: ./bench <inputs dir> [warmup s] [iterations] [iteration s]
 * Prints one JSON line per level and file (see ../README.md). */
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include <yaml.h>

static const char *FILES[] = {"cgmes-core.yml", "cgmes-dynamics.yml", "TC57CIM.yml", "docker-compose.yaml", "geo.yaml"};

static double now(void) {
  struct timespec t;
  clock_gettime(CLOCK_MONOTONIC, &t);
  return t.tv_sec + t.tv_nsec / 1e9;
}

static long events(const unsigned char *s, size_t len) {
  yaml_parser_t p;
  yaml_event_t e;
  long n = 0;
  yaml_parser_initialize(&p);
  yaml_parser_set_input_string(&p, s, len);
  for (;;) {
    if (!yaml_parser_parse(&p, &e)) { n = -1; break; }
    int done = e.type == YAML_STREAM_END_EVENT;
    yaml_event_delete(&e);
    n++;
    if (done) break;
  }
  yaml_parser_delete(&p);
  return n;
}

static long tree(const unsigned char *s, size_t len) {
  yaml_parser_t p;
  yaml_document_t d;
  long docs = 0;
  yaml_parser_initialize(&p);
  yaml_parser_set_input_string(&p, s, len);
  for (;;) {
    if (!yaml_parser_load(&p, &d)) { docs = -1; break; }
    int empty = yaml_document_get_root_node(&d) == NULL;
    yaml_document_delete(&d);
    if (empty) break;
    docs++;
  }
  yaml_parser_delete(&p);
  return docs;
}

typedef long (*run_fn)(const unsigned char *, size_t);

static void measure(const char *level, run_fn f, const char *file, const unsigned char *s, size_t len,
                    double warmup, int iters, double iter_time) {
  double end = now() + warmup;
  do {
    if (f(s, len) < 0) {
      printf("{\"record\":\"error\",\"lang\":\"c\",\"impl\":\"libyaml\",\"level\":\"%s\",\"file\":\"%s\"}\n", level, file);
      return;
    }
  } while (now() < end);
  double sum = 0, rates[64];
  for (int i = 0; i < iters; i++) {
    double start = now(), elapsed;
    long n = 0;
    do { f(s, len); n++; elapsed = now() - start; } while (elapsed < iter_time);
    rates[i] = n / elapsed;
    sum += rates[i];
  }
  printf("{\"record\":\"result\",\"lang\":\"c\",\"impl\":\"libyaml\",\"version\":\"%s\",\"level\":\"%s\",\"file\":\"%s\",\"ops_s\":%f,\"iters\":[",
         yaml_get_version_string(), level, file, sum / iters);
  for (int i = 0; i < iters; i++) printf(i ? ",%f" : "%f", rates[i]);
  printf("]}\n");
  fflush(stdout);
}

int main(int argc, char **argv) {
  const char *root = argv[1];
  double warmup = argc > 2 ? atof(argv[2]) : 3;
  int iters = argc > 3 ? atoi(argv[3]) : 5;
  double iter_time = argc > 4 ? atof(argv[4]) : 1;
  if (iters > 64) iters = 64;
  for (size_t i = 0; i < sizeof FILES / sizeof *FILES; i++) {
    char path[4096];
    const char *f = FILES[i];
    size_t fl = strlen(f);
    snprintf(path, sizeof path, strcmp(f + fl - 4, ".yml") == 0 ? "%s/linkml/%s" : "%s/%s", root, f);
    FILE *fp = fopen(path, "rb");
    if (!fp) { perror(path); return 1; }
    fseek(fp, 0, SEEK_END);
    size_t len = ftell(fp);
    fseek(fp, 0, SEEK_SET);
    unsigned char *s = malloc(len);
    if (fread(s, 1, len, fp) != len) { perror(path); return 1; }
    fclose(fp);
    printf("{\"record\":\"check\",\"impl\":\"libyaml\",\"file\":\"%s\",\"events\":%ld}\n", f, events(s, len));
    measure("events", events, f, s, len, warmup, iters, iter_time);
    measure("tree", tree, f, s, len, warmup, iters, iter_time);
    free(s);
  }
  return 0;
}
