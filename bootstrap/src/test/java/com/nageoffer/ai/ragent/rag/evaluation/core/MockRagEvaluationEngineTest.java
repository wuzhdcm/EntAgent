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

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nageoffer.ai.ragent.rag.core.retrieval.postprocessor.SourceDiversitySelector;
import com.nageoffer.ai.ragent.rag.evaluation.controller.request.RagEvaluationRunRequest;
import com.nageoffer.ai.ragent.rag.evaluation.dao.entity.RagEvalCaseDO;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MockRagEvaluationEngineTest {
    private final MockRagEvaluationEngine engine =
            new MockRagEvaluationEngine(new ObjectMapper(), new SourceDiversitySelector());

    @Test
    void sourceDiversityImprovesRecallWithoutChangingMockPrediction() {
        RagEvalCaseDO evalCase = caseWithCandidates(
                "[\"制度A\",\"制度B\"]",
                "[{\"id\":\"a1\",\"docId\":\"a\",\"source\":\"制度A\",\"text\":\"a1\",\"score\":0.98},"
                        + "{\"id\":\"a2\",\"docId\":\"a\",\"source\":\"制度A\",\"text\":\"a2\",\"score\":0.96},"
                        + "{\"id\":\"b1\",\"docId\":\"b\",\"source\":\"制度B\",\"text\":\"b1\",\"score\":0.90}]",
                "[]");
        RagEvaluationRunRequest baseline = config("VECTOR_ONLY", false, 2);
        RagEvaluationRunRequest optimized = config("VECTOR_ONLY", true, 2);
        optimized.setMaxChunksPerDocument(1);

        RagEvaluationRequestChain.EvaluationResult before = engine.evaluate(evalCase, baseline);
        RagEvaluationRequestChain.EvaluationResult after = engine.evaluate(evalCase, optimized);

        assertThat(before.recallAtK()).isEqualTo(0.5);
        assertThat(after.recallAtK()).isEqualTo(1.0);
        assertThat(before.reciprocalRank()).isEqualTo(1.0);
        assertThat(after.reciprocalRank()).isEqualTo(1.0);
        assertThat(after.actualIntent()).isEqualTo(before.actualIntent());
        assertThat(after.retrievedSources()).containsExactly("制度A", "制度B");
    }

    @Test
    void hybridRrfRecoversKeywordOnlySource() {
        RagEvalCaseDO evalCase = caseWithCandidates(
                "[\"招聘流程\",\"岗位职级\"]",
                "[{\"id\":\"hire1\",\"docId\":\"hire\",\"source\":\"招聘流程\",\"text\":\"初筛\",\"score\":0.95},"
                        + "{\"id\":\"hire2\",\"docId\":\"hire\",\"source\":\"招聘流程\",\"text\":\"面试\",\"score\":0.92}]",
                "[{\"id\":\"grade1\",\"docId\":\"grade\",\"source\":\"岗位职级\",\"text\":\"职级\",\"score\":0.88},"
                        + "{\"id\":\"hire1\",\"docId\":\"hire\",\"source\":\"招聘流程\",\"text\":\"初筛\",\"score\":0.95}]");
        RagEvaluationRunRequest config = config("HYBRID", true, 2);
        config.setMaxChunksPerDocument(1);

        RagEvaluationRequestChain.EvaluationResult result = engine.evaluate(evalCase, config);

        assertThat(result.recallAtK()).isEqualTo(1.0);
        assertThat(result.reciprocalRank()).isEqualTo(1.0);
        assertThat(result.sourceHit()).isTrue();
        assertThat(result.retrievedSources()).containsExactlyInAnyOrder("招聘流程", "岗位职级");
    }

    @Test
    void calculatesDocumentLevelReciprocalRankFromSelectedOrder() {
        RagEvalCaseDO evalCase = caseWithCandidates(
                "[\"目标制度\"]",
                "[{\"id\":\"other\",\"docId\":\"other\",\"source\":\"其他制度\",\"text\":\"other\",\"score\":0.98},"
                        + "{\"id\":\"target\",\"docId\":\"target\",\"source\":\"目标制度\",\"text\":\"target\",\"score\":0.95}]",
                "[]");

        RagEvaluationRequestChain.EvaluationResult result =
                engine.evaluate(evalCase, config("VECTOR_ONLY", false, 2));

        assertThat(result.recallAtK()).isEqualTo(1.0);
        assertThat(result.reciprocalRank()).isEqualTo(0.5);
    }

    @Test
    void recordsEvidenceRefusalAndToolSelection() {
        RagEvalCaseDO evalCase = caseWithCandidates("[]", "[]", "[]");
        evalCase.setShouldRefuse(true);
        evalCase.setExpectedTool(null);
        evalCase.setMockResponseJson(
                "{\"actualIntent\":\"it.security.secret\",\"actualTool\":null,\"refused\":true,\"latencyMs\":63}");
        evalCase.setExpectedIntent("it.security.secret");

        RagEvaluationRequestChain.EvaluationResult result =
                engine.evaluate(evalCase, config("VECTOR_ONLY", false, 3));

        assertThat(result.refusalCorrect()).isTrue();
        assertThat(result.toolCorrect()).isTrue();
        assertThat(result.recallAtK()).isZero();
        assertThat(result.reciprocalRank()).isZero();
        assertThat(result.sourceHit()).isFalse();
        assertThat(result.latencyMs()).isEqualTo(63);
        assertThat(result.executedStages()).containsExactly(
                "question-input", "intent-and-tool-routing", "multi-channel-retrieval",
                "fusion-rerank-and-source-selection", "evidence-refusal", "response-output");
    }

    private RagEvalCaseDO caseWithCandidates(String expectedSources, String vector, String keyword) {
        return RagEvalCaseDO.builder()
                .expectedIntent("policy.leave")
                .expectedSourcesJson(expectedSources)
                .shouldRefuse(false)
                .mockResponseJson(
                        "{\"actualIntent\":\"policy.leave\",\"actualTool\":null,\"refused\":false,\"latencyMs\":80}")
                .vectorCandidatesJson(vector)
                .keywordCandidatesJson(keyword)
                .build();
    }

    private RagEvaluationRunRequest config(String retrievalMode, boolean diversity, int topK) {
        RagEvaluationRunRequest request = new RagEvaluationRunRequest();
        request.setRetrievalMode(retrievalMode);
        request.setTopK(topK);
        request.setSourceDiversityEnabled(diversity);
        return request;
    }
}
