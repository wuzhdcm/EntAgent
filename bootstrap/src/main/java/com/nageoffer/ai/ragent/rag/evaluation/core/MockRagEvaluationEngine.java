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

package com.nageoffer.ai.ragent.rag.evaluation.core;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nageoffer.ai.ragent.framework.convention.RetrievedChunk;
import com.nageoffer.ai.ragent.framework.exception.ClientException;
import com.nageoffer.ai.ragent.rag.core.retrieval.postprocessor.SourceDiversitySelector;
import com.nageoffer.ai.ragent.rag.evaluation.controller.request.RagEvaluationRunRequest;
import com.nageoffer.ai.ragent.rag.evaluation.dao.entity.RagEvalCaseDO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

@Component
@RequiredArgsConstructor
public class MockRagEvaluationEngine implements RagEvaluationRequestChain {
    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() { };
    private static final TypeReference<List<Candidate>> CANDIDATE_LIST = new TypeReference<>() { };

    private final ObjectMapper objectMapper;
    private final SourceDiversitySelector diversitySelector;

    @Override
    public boolean supports(String mode) {
        return "MOCK".equalsIgnoreCase(mode);
    }

    @Override
    public EvaluationResult execute(RagEvalCaseDO evalCase, RagEvaluationRunRequest config) {
        MockResponse response = read(evalCase.getMockResponseJson(), MockResponse.class);
        List<Candidate> vector = read(evalCase.getVectorCandidatesJson(), CANDIDATE_LIST);
        List<Candidate> keyword = read(evalCase.getKeywordCandidatesJson(), CANDIDATE_LIST);
        List<Candidate> ranked = "HYBRID".equalsIgnoreCase(config.getRetrievalMode())
                ? fuse(vector, keyword, config)
                : new ArrayList<>(vector);
        ranked.removeIf(candidate -> candidate.score() < config.getRerankThreshold());

        List<RetrievedChunk> chunks = ranked.stream().map(this::toChunk).toList();
        List<RetrievedChunk> selected = Boolean.TRUE.equals(config.getSourceDiversityEnabled())
                ? diversitySelector.select(chunks, config.getTopK(), config.getMaxChunksPerDocument())
                : chunks.stream().limit(config.getTopK()).toList();
        List<String> retrievedSources = selected.stream()
                .map(RetrievedChunk::getDocName)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        List<String> expectedSources = read(evalCase.getExpectedSourcesJson(), STRING_LIST);
        long matched = expectedSources.stream().filter(retrievedSources::contains).count();
        double recall = expectedSources.isEmpty() ? 0.0 : (double) matched / expectedSources.size();
        boolean sourceHit = !expectedSources.isEmpty() && matched > 0;
        double reciprocalRank = reciprocalRank(retrievedSources, expectedSources);
        boolean intentCorrect = same(evalCase.getExpectedIntent(), response.actualIntent());
        boolean toolCorrect = same(evalCase.getExpectedTool(), response.actualTool());
        boolean refusalCorrect = !Boolean.TRUE.equals(evalCase.getShouldRefuse()) || response.refused();

        return new EvaluationResult(response.actualIntent(), response.actualTool(), response.refused(),
                retrievedSources, response.latencyMs(), intentCorrect, recall, sourceHit,
                reciprocalRank, toolCorrect, refusalCorrect, ranked.size(), List.of(
                        "question-input", "intent-and-tool-routing", "multi-channel-retrieval",
                        "fusion-rerank-and-source-selection", "evidence-refusal", "response-output"));
    }

    public EvaluationResult evaluate(RagEvalCaseDO evalCase, RagEvaluationRunRequest config) {
        return execute(evalCase, config);
    }

    private List<Candidate> fuse(List<Candidate> vector, List<Candidate> keyword,
                                 RagEvaluationRunRequest config) {
        Map<String, Candidate> candidates = new LinkedHashMap<>();
        Map<String, Double> scores = new LinkedHashMap<>();
        accumulate(vector, config.getVectorWeight(), config.getRrfK(), candidates, scores);
        accumulate(keyword, config.getKeywordWeight(), config.getRrfK(), candidates, scores);
        List<Candidate> fused = new ArrayList<>(candidates.values());
        fused.sort(Comparator.comparingDouble((Candidate item) -> scores.get(item.id())).reversed());
        return fused;
    }

    private void accumulate(List<Candidate> channel, double weight, int rrfK,
                            Map<String, Candidate> candidates, Map<String, Double> scores) {
        for (int index = 0; index < channel.size(); index++) {
            Candidate candidate = channel.get(index);
            candidates.merge(candidate.id(), candidate, (left, right) ->
                    left.score() >= right.score() ? left : right);
            scores.merge(candidate.id(), weight / (rrfK + index + 1), Double::sum);
        }
    }

    private RetrievedChunk toChunk(Candidate candidate) {
        return RetrievedChunk.builder()
                .id(candidate.id())
                .docId(candidate.docId())
                .docName(candidate.source())
                .text(candidate.text())
                .score((float) candidate.score())
                .build();
    }

    private boolean same(String expected, String actual) {
        return normalize(expected).equals(normalize(actual));
    }

    /**
     * Document-level MRR: the reciprocal position of the first expected document in selected results.
     */
    private double reciprocalRank(List<String> retrievedSources, List<String> expectedSources) {
        for (int index = 0; index < retrievedSources.size(); index++) {
            if (expectedSources.contains(retrievedSources.get(index))) {
                return 1.0 / (index + 1);
            }
        }
        return 0.0;
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private <T> T read(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException ex) {
            throw new ClientException("评测用例 Mock JSON 无法解析: " + ex.getOriginalMessage());
        }
    }

    private <T> T read(String json, TypeReference<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException ex) {
            throw new ClientException("评测用例候选 JSON 无法解析: " + ex.getOriginalMessage());
        }
    }

    public record Candidate(String id, String docId, String source, String text, double score) {
    }

    public record MockResponse(String actualIntent, String actualTool, boolean refused, long latencyMs) {
    }

}
