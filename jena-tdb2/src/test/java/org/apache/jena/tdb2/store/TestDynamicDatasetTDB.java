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

package org.apache.jena.tdb2.store;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import org.apache.jena.atlas.iterator.Iter;
import org.apache.jena.query.Dataset;
import org.apache.jena.query.Query;
import org.apache.jena.query.QueryFactory;
import org.apache.jena.query.ReadWrite;
import org.apache.jena.sparql.algebra.Algebra;
import org.apache.jena.sparql.algebra.Op;
import org.apache.jena.sparql.core.AbstractTestDynamicDataset;
import org.apache.jena.sparql.core.DatasetGraph;
import org.apache.jena.sparql.core.DynamicDatasets;
import org.apache.jena.tdb2.junit.TL;

public class TestDynamicDatasetTDB extends AbstractTestDynamicDataset
{
    @Override
    protected Dataset createDataset()
    {
        Dataset ds = TL.createTestDatasetMem();
        ds.begin(ReadWrite.WRITE);
        return ds;
    }

    @Override
    protected void releaseDataset(Dataset ds) { ds.abort(); TL.expel(ds); }

    // Quad form is not normally used for a dynamic dataset because it is not a TDB2 dataset
    // even though its graphs are TDB2 graphs.
    @Test public void dynamic_quads_1() { testCountQuads("{ GRAPH ?g { ?s <uri:p> ?o } }", 2); }

    @Test public void dynamic_quads_2() { testCountQuads("{ GRAPH ?g { ?s <uri:p> ?o FILTER(?o != 1) } }", 1); }

    private void testCountQuads(String pattern, int expected) {
        Query query = QueryFactory.create("SELECT * FROM NAMED <graph:1> FROM NAMED <graph:2> "+pattern);
        DatasetGraph dynamic = DynamicDatasets.dynamicDataset(query.getDatasetDescription(), dataset.asDatasetGraph(), false);
        Op op = Algebra.toQuadForm(Algebra.compile(query));
        assertEquals(expected, Iter.count(Algebra.exec(op, dynamic)));
    }
}

