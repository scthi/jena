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

package org.apache.jena.sparql.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import org.apache.jena.atlas.iterator.Iter;
import org.apache.jena.atlas.lib.StrUtils;
import org.apache.jena.graph.Graph;
import org.apache.jena.graph.Node;
import org.apache.jena.graph.NodeFactory;
import org.apache.jena.graph.Triple;
import org.apache.jena.graph.impl.WrappedGraph;
import org.apache.jena.sparql.core.DatasetGraph;
import org.apache.jena.sparql.core.DatasetGraphFactory;
import org.apache.jena.sparql.core.DatasetGraphWrapper;
import org.apache.jena.sparql.core.GraphView;
import org.apache.jena.sparql.sse.Item;
import org.apache.jena.sparql.sse.SSE;
import org.apache.jena.sparql.sse.builders.BuilderGraph;
import org.apache.jena.util.iterator.ExtendedIterator;
import org.apache.jena.util.iterator.WrappedIterator;

public class TestGraphUnionRead
{
    private static String dataStr = StrUtils.strjoinNL(
      "(dataset" ,
      "  (graph" ,
      "   (triple <http://example/s> <http://example/p> 'dft')" ,
      "   (triple <http://example/s> <http://example/p> <http://example/o>)" ,
      " )" ,
      " (graph <http://example/g1>",
      "   (triple <http://example/s> <http://example/p> 'g1')",
      "   (triple <http://example/s> <http://example/p> <http://example/o>)",
      " )",
      " (graph <http://example/g2>",
      "   (triple <http://example/s> <http://example/p> 'g2')",
      "   (triple <http://example/s> <http://example/p> <http://example/o>)",
      " )",
      " (graph <http://example/g3>",
      "   (triple <http://example/s> <http://example/p> 'g3')",
      "   (triple <http://example/s> <http://example/p> <http://example/o>)",
      " ))");
    private static DatasetGraph dsg = null;
    static {
        Item item = SSE.parse(dataStr);
        dsg = BuilderGraph.buildDataset(item);
    }
    private static Node gn1 = SSE.parseNode("<http://example/g1>");
    private static Node gn2 = SSE.parseNode("<http://example/g2>");
    private static Node gn3 = SSE.parseNode("<http://example/g3>");
    private static Node gn9 = SSE.parseNode("<http://example/g9>");

    @Test
    public void gr_union_01() {
        List<Node> gnodes = list(gn1, gn2);
        Graph g = new GraphUnionRead(dsg, gnodes);
        long x = Iter.count(g.find(null, null, null));
        assertEquals(3, x);
    }

    @Test
    public void gr_union_02() {
        List<Node> gnodes = list(gn1, gn2);
        Graph g = new GraphUnionRead(dsg, gnodes);
        Node s = NodeFactory.createURI("http://example/s");
        long x = Iter.count(g.find(s, null, null));
        assertEquals(3, x);
    }

    @Test
    public void gr_union_03() {
        List<Node> gnodes = list(gn1, gn2, gn9);
        Graph g = new GraphUnionRead(dsg, gnodes);
        Node o = NodeFactory.createLiteralString("g2");
        long x = Iter.count(g.find(null, null, o));
        assertEquals(1, x);
    }

    @Test
    public void gr_union_04() {
        List<Node> gnodes = list(gn9);
        Graph g = new GraphUnionRead(dsg, gnodes);
        long x = Iter.count(g.find(null, null, null));
        assertEquals(0, x);
    }

    @Test
    public void gr_union_05() {
        List<Node> gnodes = list();
        Graph g = new GraphUnionRead(dsg, gnodes);
        long x = Iter.count(g.find(null, null, null));
        assertEquals(0, x);
    }

    @Test
    public void gr_union_06() {
        List<Node> gnodes = list(gn1, gn1);
        Graph g = new GraphUnionRead(dsg, gnodes);
        long x = Iter.count(g.find(null, null, null));
        assertEquals(2, x);
    }

    @Test
    public void gr_union_of_one_1() {
        List<Node> gnodes = list(gn2);
        Graph g = new GraphUnionRead(dsg, gnodes);
        long x1 = Iter.count(g.find(null, null, null));
        assertEquals(2, x1);
        Node o = NodeFactory.createLiteralString("g2");
        long x2 = Iter.count(g.find(null, null, o));
        assertEquals(1, x2);
    }

    @Test
    public void gr_union_lazy_1() {
        DatasetGraphRecorder recorder = new DatasetGraphRecorder(dsg);
        Graph g = new GraphUnionRead(recorder, list(gn1, gn2, gn3));
        ExtendedIterator<Triple> iter = g.find();
        iter.next();
        // Only as much as needed.
        assertEquals(list(gn1), recorder.graphsRead);
        assertEquals(1, recorder.openIterators);
        iter.close();
        assertEquals(list(gn1), recorder.graphsRead);
        assertEquals(0, recorder.openIterators);
    }

    @Test
    public void gr_union_lazy_2() {
        DatasetGraphRecorder recorder = new DatasetGraphRecorder(dsg);
        Graph g = new GraphUnionRead(recorder, list(gn1, gn9, gn2, gn3));
        ExtendedIterator<Triple> iter = g.find();
        // Read to the end, no close.
        assertEquals(4, Iter.count(iter));
        assertEquals(list(gn1, gn2, gn3), recorder.graphsRead);
        assertEquals(0, recorder.openIterators);
    }

    @Test
    public void gr_union_lazy_contains() {
        DatasetGraphRecorder recorder = new DatasetGraphRecorder(dsg);
        Graph g = new GraphUnionRead(recorder, list(gn1, gn2, gn3));
        assertTrue(g.contains(null, null, NodeFactory.createLiteralString("g2")));
        assertEquals(list(gn1, gn2), recorder.graphsRead);
        assertEquals(0, recorder.openIterators);
    }

    @Test
    public void gr_union_no_auto_create() {
        DatasetGraph dsg1 = DatasetGraphFactory.createGeneral();
        dsg1.add(gn1, gn1, gn1, gn1);
        Graph g = new GraphUnionRead(dsg1, list(gn1, gn9));
        assertEquals(1, Iter.count(g.find()));
        assertFalse(dsg1.containsGraph(gn9));
    }

    @Test
    public void gr_union_graph_added_later() {
        DatasetGraph dsg1 = DatasetGraphFactory.create();
        dsg1.add(gn1, gn1, gn1, gn1);
        Graph g = new GraphUnionRead(dsg1, list(gn1, gn9));
        assertEquals(1, Iter.count(g.find()));
        dsg1.add(gn9, gn9, gn9, gn9);
        assertEquals(2, Iter.count(g.find()));
    }

    @Test
    public void gr_union_graph_deleted_later() {
        DatasetGraph dsg1 = DatasetGraphFactory.createTxnMem();
        dsg1.add(gn1, gn1, gn1, gn1);
        dsg1.add(gn2, gn2, gn2, gn2);
        Graph g = new GraphUnionRead(dsg1, list(gn1, gn2));
        assertEquals(2, Iter.count(g.find()));
        dsg1.removeGraph(gn2);
        assertEquals(1, Iter.count(g.find()));
        dsg1.add(gn2, gn2, gn2, gn2);
        assertEquals(2, Iter.count(g.find()));
    }

    // A graph of one dataset used in another dataset.
    @Test
    public void gr_union_graph_replaced_later() {
        DatasetGraph storage = DatasetGraphFactory.createTxnMem();
        storage.add(gn1, gn1, gn1, gn1);
        DatasetGraph dsg1 = DatasetGraphFactory.createGeneral();
        dsg1.addGraph(gn1, storage.getGraph(gn1));
        Graph g = new GraphUnionRead(dsg1, list(gn1, gn2));
        assertEquals(1, Iter.count(g.find()));
        dsg1.addGraph(gn1, storage.getGraph(gn9));
        assertEquals(0, Iter.count(g.find()));
    }

    @Test
    public void gr_union_one_existence_check() {
        List<Node> checks = new ArrayList<>();
        DatasetGraph dsg1 = new DatasetGraphWrapper(DatasetGraphFactory.createTxnMem()) {
            @Override
            public boolean containsGraph(Node graphNode) {
                checks.add(graphNode);
                return super.containsGraph(graphNode);
            }
            @Override
            public Graph getGraph(Node graphNode) {
                return GraphView.createNamedGraph(this, graphNode);
            }
        };
        dsg1.add(gn1, gn1, gn1, gn1);
        Graph g = new GraphUnionRead(dsg1, list(gn1, gn9));
        assertEquals(1, Iter.count(g.find()));
        assertEquals(1, Iter.count(g.find()));
        // The graph that does not exist is checked again.
        assertEquals(list(gn1, gn9, gn9), checks);
    }

    /** Records which named graphs are read and how many of the iterators are open. */
    private static class DatasetGraphRecorder extends DatasetGraphWrapper {
        final List<Node> graphsRead = new ArrayList<>();
        int openIterators = 0;

        DatasetGraphRecorder(DatasetGraph dsg) { super(dsg); }

        @Override
        public Graph getGraph(Node graphNode) {
            return new WrappedGraph(super.getGraph(graphNode)) {
                @Override
                public ExtendedIterator<Triple> find(Triple m) {
                    graphsRead.add(graphNode);
                    openIterators++;
                    return WrappedIterator.create(Iter.onClose(super.find(m), ()->openIterators--));
                }
            };
        }
    }

    @Test
    public void gr_union_prefixes() {
        Graph graph = setupPrefixGraph("ex", "http://example/");

        DatasetGraph dsg = DatasetGraphFactory.createGeneral();
        dsg.addGraph(gn1, graph);

        GraphUnionRead gUnionRead = new GraphUnionRead(dsg, List.of(gn1));
        assertNotNull(gUnionRead.getPrefixMapping().getNsPrefixURI("ex"));
    }

    @Test
    public void gr_union_prefixes_bad_PrefixMapping() {
        // Not valid.
        Graph graph = setupPrefixGraph("-", "http://example/");

        // Test : Must be createGeneral
        DatasetGraph dsg = DatasetGraphFactory.createGeneral();
        dsg.addGraph(gn1, graph);

        // Builds a PrefixMapping when created.
        GraphUnionRead gUnionRead = new GraphUnionRead(dsg, List.of(gn1));
        // .. but skips the unacceptable prefix.
        assertTrue(gUnionRead.getPrefixMapping().hasNoMappings());
    }

    private static Graph setupPrefixGraph(String prefix, String uriStr) {
        // Must be createTxnMem
        DatasetGraph dsg = DatasetGraphFactory.createTxnMem();
        dsg.prefixes().add(prefix, uriStr);
        Graph graph = dsg.getDefaultGraph();
        // Check it has the prefix.
        assertFalse(graph.getPrefixMapping().hasNoMappings());
        assertTrue(graph.getPrefixMapping().getNsPrefixURI(prefix) != null);
        assertTrue(graph.getPrefixMapping().getNsPrefixMap().containsKey(prefix));
        return graph;
    }

    static List<Node> list(Node...x) {
        return Arrays.asList(x);
    }
}
