/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.nageoffer.ai.ragent.rag.core.retrieval.postprocessor;

import com.nageoffer.ai.ragent.framework.convention.RetrievedChunk;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SourceDiversitySelectorTest {

    private final SourceDiversitySelector selector = new SourceDiversitySelector();

    @Test
    void limitsDominantDocumentWhilePreservingRanking() {
        List<RetrievedChunk> selected = selector.select(List.of(
                chunk("a1", "doc-a"),
                chunk("a2", "doc-a"),
                chunk("a3", "doc-a"),
                chunk("b1", "doc-b"),
                chunk("c1", "doc-c")
        ), 4, 2);

        assertEquals(List.of("a1", "a2", "b1", "c1"), selected.stream().map(RetrievedChunk::getId).toList());
    }

    @Test
    void fillsFromOriginalRankingWhenSourcesAreInsufficient() {
        List<RetrievedChunk> selected = selector.select(List.of(
                chunk("a1", "doc-a"),
                chunk("a2", "doc-a"),
                chunk("a3", "doc-a")
        ), 3, 1);

        assertEquals(List.of("a1", "a2", "a3"), selected.stream().map(RetrievedChunk::getId).toList());
    }

    @Test
    void treatsChunksWithoutSourceMetadataAsIndependentCandidates() {
        List<RetrievedChunk> selected = selector.select(List.of(
                chunk("x1", null),
                chunk("x2", null),
                chunk("x3", null)
        ), 2, 1);

        assertEquals(List.of("x1", "x2"), selected.stream().map(RetrievedChunk::getId).toList());
    }

    private RetrievedChunk chunk(String id, String docId) {
        return RetrievedChunk.builder().id(id).text(id).docId(docId).build();
    }
}
