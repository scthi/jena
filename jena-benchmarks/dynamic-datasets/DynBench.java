/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 *
 *   SPDX-License-Identifier: Apache-2.0
 */

import java.io.PrintStream;
import java.nio.file.*;
import java.util.*;
import org.apache.jena.graph.*;
import org.apache.jena.query.*;
import org.apache.jena.sparql.core.*;
import org.apache.jena.sparql.exec.*;
import org.apache.jena.system.Txn;
import org.apache.jena.tdb2.*;

/**
 * Queries on dynamic datasets over a synthetic TDB2 database: 100 named graphs with about 5000 triples each.
 * Same calls as Fuseki: DynamicDatasets.dynamicDataset over the database, then QueryExec on the result.
 * The time includes building the view.
 *
 * Usage: DynBench load DIR | DynBench run DIR VARIANT CSV [query-regex]
 */
public class DynBench {
    static final String NS = "http://example/";
    static final int GRAPHS = 100, SUBJECTS = 1000;
    static Node n(String x) { return NodeFactory.createURI(NS+x); }

    public static void main(String[] a) throws Exception {
        if ( a[0].equals("load") ) { load(a[1]); return; }
        run(a[1], a[2], a[3], a.length > 4 ? a[4] : ".*");
    }

    static void load(String dir) {
        DatasetGraph dsg = DatabaseMgr.connectDatasetGraph(dir);
        Node type = n("type"), name = n("name"), ref = n("ref"), status = n("status"), val = n("val"), label = n("label");
        Txn.executeWrite(dsg, () -> {
            for ( int g = 0; g < GRAPHS; g++ ) {
                Node gn = n("g"+g);
                for ( int c = 0; c < 5; c++ )
                    dsg.add(gn, n("C"+c), label, NodeFactory.createLiteralString("class "+c));   // same in all graphs
                for ( int i = 0; i < SUBJECTS; i++ ) {
                    Node s = n("s"+g+"-"+i);
                    dsg.add(gn, s, type, n("C"+(i%5)));
                    dsg.add(gn, s, name, NodeFactory.createLiteralString("name "+g+" "+i));
                    dsg.add(gn, s, ref, n("s"+g+"-"+((i*7+3)%SUBJECTS)));
                    dsg.add(gn, s, status, NodeFactory.createLiteralString(i%100 == 0 ? "archived" : "active"));
                    dsg.add(gn, s, val, NodeFactory.createLiteralDT(Integer.toString(i), org.apache.jena.datatypes.xsd.XSDDatatype.XSDinteger));
                }
            }
        });
        Txn.executeRead(dsg, () -> System.out.println("quads: "+org.apache.jena.atlas.iterator.Iter.count(dsg.find())));
    }

    record Q(String name, String pattern, boolean dftK, boolean namedK, boolean dftOne) {}
    static final List<Q> QUERIES = List.of(
        // graphs visible as named graphs
        new Q("graph-join",       "SELECT * { GRAPH ?g { ?s :status 'archived' . ?s :ref ?r . ?r :name ?n } }", false, true, false),
        new Q("graph-join-badorder", "SELECT * { GRAPH ?g { ?s :name ?n . ?s :ref ?r . ?s :status 'archived' } }", false, true, false),
        new Q("graph-join-large", "SELECT * { GRAPH ?g { ?s :type :C1 . ?s :ref ?r . ?r :name ?n } }", false, true, false),
        new Q("graph-join-count", "SELECT (count(*) AS ?c) { GRAPH ?g { ?s :type :C1 . ?s :ref ?r . ?r :ref ?r2 . ?r2 :type :C3 } }", false, true, false),
        new Q("graph-join-filter", "SELECT * { GRAPH ?g { ?s :type :C1 . ?s :val ?v . ?s :ref ?r . ?r :name ?n FILTER(?v > 900) } }", false, true, false),
        new Q("graph-1000rows",   "SELECT * { ?x :val ?v . GRAPH ?g { ?s :ref ?x } }", false, true, true),
        // reference without a dataset description: all 100 graphs visible, one index lookup for each row
        new Q("plain-1000rows",   "SELECT * { GRAPH :g0 { ?x :val ?v } GRAPH ?g { ?s :ref ?x } }", false, false, false),
        // graphs merged as the default graph
        new Q("dft-exists",       "SELECT * { ?s :status 'archived' FILTER EXISTS { ?s :ref ?r } }", true, false, false),
        new Q("dft-ask",          "ASK { ?s :status 'archived' }", true, false, false),
        new Q("dft-limit10",      "SELECT * { ?s :name ?n } LIMIT 10", true, false, false),
        new Q("dft-join",         "SELECT * { ?s :status 'archived' . ?s :ref ?r . ?r :name ?n }", true, false, false),
        // one default graph
        new Q("one-join",         "SELECT * { ?s :type :C1 . ?s :ref ?r . ?r :name ?n }", false, false, true),
        new Q("one-exists",       "SELECT * { ?s :type :C1 FILTER EXISTS { ?s :ref ?r } }", false, false, true),
        new Q("one-lookup",       "SELECT * { :s0-5 :name ?n }", false, false, true));

    static void run(String dir, String variant, String csv, String regex) throws Exception {
        DatasetGraph dsg = DatabaseMgr.connectDatasetGraph(dir);
        try (PrintStream out = new PrintStream(Files.newOutputStream(Path.of(csv), StandardOpenOption.CREATE, StandardOpenOption.APPEND))) {
            for ( Q q : QUERIES ) {
                if ( !q.name.matches(regex) ) continue;
                Query query = QueryFactory.create("PREFIX : <"+NS+"> "+q.pattern);
                for ( int k : new int[] {2, 20, 100} ) {
                    if ( q.dftOne && !q.namedK && k != 2 ) continue;
                    if ( !q.dftOne && !q.namedK && !q.dftK && k != 100 ) continue;
                    DatasetDescription desc = new DatasetDescription();
                    if ( q.dftOne ) desc.addDefaultGraphURI(NS+"g0");
                    for ( int i = 0; i < k; i++ ) {
                        if ( q.dftK ) desc.addDefaultGraphURI(NS+"g"+i);
                        if ( q.namedK ) desc.addNamedGraphURI(NS+"g"+i);
                    }
                    long[] first = once(dsg, desc, query);
                    long end = System.nanoTime() + 2_000_000_000L;
                    for ( int i = 0; i < 5 || System.nanoTime() < end; i++ ) once(dsg, desc, query);
                    List<Long> times = new ArrayList<>();
                    end = System.nanoTime() + 2_000_000_000L;
                    for ( int i = 0; i < 9 || System.nanoTime() < end; i++ ) {
                        long[] r = once(dsg, desc, query);
                        if ( r[1] != first[1] || r[2] != first[2] ) throw new IllegalStateException("unstable result");
                        times.add(r[0]);
                    }
                    Collections.sort(times);
                    int kk = (q.dftOne && !q.namedK) ? 1 : k;
                    out.printf(Locale.ROOT, "%s,%s,%d,%.3f,%.3f,%d,%d,%s%n", variant, q.name, kk, times.get(times.size()/2)/1e6,
                               times.get(times.size()/10)/1e6, times.size(), first[1], Long.toHexString(first[2]));
                }
            }
        }
    }

    /** time, rows, order-independent hash. For LIMIT without ORDER BY the hash is not comparable between variants. */
    static long[] once(DatasetGraph dsg, DatasetDescription desc, Query query) {
        return Txn.calculateRead(dsg, () -> {
            long t0 = System.nanoTime();
            DatasetGraph view = DynamicDatasets.dynamicDataset(desc, dsg, false);
            long rows = 0, hash = 0;
            try ( QueryExec e = QueryExec.dataset(view).query(query).build() ) {
                if ( query.isAskType() )
                    rows = e.ask() ? 1 : 0;
                else {
                    RowSet rs = e.select();
                    while ( rs.hasNext() ) {
                        var b = rs.next();
                        long h = 0;
                        for ( var v : (Iterable<org.apache.jena.sparql.core.Var>)b::vars ) h += 31L * v.hashCode() ^ b.get(v).hashCode();
                        rows++; hash += h * 0x9E3779B97F4A7C15L;
                    }
                }
            }
            return new long[] {System.nanoTime()-t0, rows, hash};
        });
    }
}
