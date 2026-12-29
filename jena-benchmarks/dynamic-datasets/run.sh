#!/usr/bin/env bash
# Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
# the License. You may obtain a copy of the License at https://www.apache.org/licenses/LICENSE-2.0
#
#   SPDX-License-Identifier: Apache-2.0

# Run DynBench with the classes of a Jena checkout. See README.md.
#   run.sh JENA_DIR load DB_DIR
#   run.sh JENA_DIR run DB_DIR VARIANT CSV [QUERY_REGEX]

set -eu
here=$(cd "$(dirname "$0")" && pwd)
jena=$(cd "$1" && pwd)
shift

# Compile with all required modules, so that no jena-* jar from the local Maven repository is used.
mvn -q -f "$jena/pom.xml" -pl jena-tdb2 -am test-compile dependency:build-classpath -Dmdep.outputFile=target/bench.classpath
cp="$jena/jena-tdb2/target/classes:$(cat "$jena/jena-tdb2/target/bench.classpath")"
out="$jena/jena-tdb2/target/bench"
mkdir -p "$out"
javac -d "$out" -cp "$cp" "$here/DynBench.java"
java -Xmx4g -XX:+UseSerialGC -cp "$out:$cp" DynBench "$@"
