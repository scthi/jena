#!/usr/bin/env python3
# Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
# the License. You may obtain a copy of the License at https://www.apache.org/licenses/LICENSE-2.0
#
#   SPDX-License-Identifier: Apache-2.0

"""Print the CSV of DynBench as a table: fastest and slowest of the medians of all rounds, in ms."""
import collections, csv, sys

times, hashes, variants = collections.defaultdict(list), collections.defaultdict(set), []
with open(sys.argv[1]) as f:
    for variant, query, graphs, median, p10, runs, rows, hash in csv.reader(l for l in f if not l.startswith('#')):
        if variant not in variants:
            variants.append(variant)
        times[query, graphs, variant].append(float(median))
        hashes[query, graphs].add((rows, hash))

def ms(t):
    return f'{t:.0f}' if t >= 100 else f'{t:.3g}'

print('| Query | Graphs | Rows | ' + ' | '.join(variants) + ' | Same result |')
print('|---|---|---|' + '---|' * (len(variants) + 1))
for (query, graphs), h in hashes.items():
    cells = [f'{ms(min(t))} - {ms(max(t))}' if t else '' for t in (times[query, graphs, v] for v in variants)]
    print(f'| {query} | {graphs} | {min(h)[0]} | ' + ' | '.join(cells) + f' | {"yes" if len(h) == 1 else "NO"} |')
