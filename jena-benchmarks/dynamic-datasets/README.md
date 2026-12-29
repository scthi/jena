# Benchmark: queries on dynamic datasets in TDB2

`DynBench` measures queries with `FROM` / `FROM NAMED` on a synthetic TDB2 database: 100 named graphs with 5,000 triples each. It makes the same calls as Fuseki: `DynamicDatasets.dynamicDataset`, then `QueryExec` on the result. The time includes building the view and reading all results.

It is a plain Java class, not JMH and not part of the Maven build.

## Run it

Needed: Java 21 or later, Maven, bash, about 350 MB for the database. Python 3 only for the table.

`run.sh` compiles the Jena checkout given as first argument and uses its classes. Use one checkout for each version to compare:

```
git worktree add ../jena-base 585bddb44f
git worktree add ../jena-step1 9f29170905

cd jena-benchmarks/dynamic-datasets
./run.sh ../../../jena-base  load /tmp/dynbench-db
./run.sh ../../../jena-base  run  /tmp/dynbench-db base  /tmp/result.csv
./run.sh ../../../jena-step1 run  /tmp/dynbench-db step1 /tmp/result.csv
./report.py /tmp/result.csv
```

A run with all queries takes about 3 minutes. A regular expression as last argument selects queries, for example `'dft-.*'`. Results are appended to the CSV file. Run all versions in turn, several times, and compare only times of the same round: the other work on the machine changes all times.

Each query first runs for 2 seconds to warm up, then for 2 seconds to measure. The CSV has the median, the 10th percentile, the number of runs, the number of rows and a hash of the result that does not depend on the order.

## Queries

| Name | Visible graphs | Query |
|---|---|---|
| `graph-*` | 2, 20, 100 named graphs | joins in `GRAPH ?g { ... }` |
| `graph-1000rows` | 2, 20, 100 named graphs and one default graph | 1,000 rows from the default graph, then `GRAPH ?g` with one triple pattern |
| `plain-1000rows` | no `FROM`, all 100 graphs | same, but TDB2 finds the graph with one index lookup for each row |
| `dft-*` | 2, 20, 100 graphs as default graph | `FILTER EXISTS`, `ASK`, `LIMIT 10`, join |
| `one-*` | one default graph | join, `FILTER EXISTS`, lookup of one subject |

## Results

Apple M2 Pro, 32 GB, macOS 27.3, Temurin 25.0.1, `-Xmx4g -XX:+UseSerialGC`, one query at a time, database in the file system cache. The machine was used for other work at the same time.

| Variant | Code |
|---|---|
| `base` | 585bddb44f (`main`) |
| `step1` | 9f29170905, `OpExecutorTDB2` uses the storage graph |
| `step2` | 601d2931de, `GraphUnionRead` reads the graphs lazily |
| `step3` | 28780ac806, no repeated graph lookups; contains step 2 |
| `all` | 28780ac806 with 9f29170905 cherry-picked |
| `stagegen` | `main`, but only `StageGeneratorDirectTDB` unwraps `GraphReadOnly` |

* `results/steps.csv`: all queries, 3 rounds.
* `results/stage-generator.csv`: why step 1 does not change `StageGeneratorDirectTDB`. It does not reorder the patterns, so a query with the patterns in a bad order gets about 30 times slower.

Fastest and slowest median of the 3 rounds in ms, 100 graphs (1 graph for `one-*`):

| Query | base | step1 | step2 | step3 | all |
|---|---|---|---|---|---|
| graph-join | 5.41 - 7.88 | 4.72 - 7.11 | 3.71 - 8.05 | 3.75 - 7.91 | 3.17 - 7.42 |
| graph-join-badorder | 5.32 - 7.84 | 4.66 - 7.01 | 3.63 - 7.89 | 3.68 - 7.9 | 3.06 - 7.28 |
| graph-join-large | 120 - 169 | 98.2 - 145 | 80.2 - 185 | 84.8 - 168 | 69.1 - 154 |
| graph-join-count | 99.8 - 166 | 59.6 - 85.3 | 98.7 - 152 | 115 - 142 | 63.2 - 87.8 |
| graph-join-filter | 50.4 - 80.5 | 34.3 - 49.3 | 50.4 - 67.6 | 50.7 - 71.2 | 35.9 - 49 |
| graph-1000rows | 135 - 208 | 139 - 204 | 131 - 196 | 133 - 190 | 121 - 178 |
| plain-1000rows | 1.55 - 2.27 | 1.57 - 2.36 | 1.58 - 2.33 | 1.52 - 2.32 | 1.55 - 2.31 |
| dft-exists | 388 - 658 | 385 - 666 | 178 - 275 | 46.7 - 68.8 | 49.5 - 68.4 |
| dft-ask | 0.694 - 1.11 | 0.695 - 1.24 | 0.308 - 0.499 | 0.31 - 0.566 | 0.293 - 0.563 |
| dft-limit10 | 0.754 - 1.37 | 0.754 - 1.37 | 0.313 - 0.564 | 0.314 - 0.574 | 0.297 - 0.431 |
| dft-join | 778 - 1304 | 770 - 1268 | 724 - 1174 | 182 - 263 | 184 - 261 |
| one-join | 1.44 - 2.11 | 1.44 - 2.18 | 1.45 - 2.17 | 0.624 - 0.952 | 0.529 - 0.771 |
| one-exists | 0.762 - 1.16 | 0.763 - 1.15 | 0.753 - 1.15 | 0.349 - 0.515 | 0.292 - 0.427 |
| one-lookup | 0.009 - 0.014 | 0.009 - 0.014 | 0.009 - 0.014 | 0.006 - 0.01 | 0.006 - 0.009 |

All variants return the same results.
