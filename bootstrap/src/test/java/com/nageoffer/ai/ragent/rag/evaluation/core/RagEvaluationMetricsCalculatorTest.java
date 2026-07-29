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
import com.nageoffer.ai.ragent.rag.evaluation.controller.vo.RagEvaluationModels.Metrics;
import com.nageoffer.ai.ragent.rag.evaluation.dao.entity.RagEvalCaseDO;
import com.nageoffer.ai.ragent.rag.evaluation.dao.entity.RagEvalCaseResultDO;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RagEvaluationMetricsCalculatorTest {
    private final RagEvaluationMetricsCalculator calculator =
            new RagEvaluationMetricsCalculator(new ObjectMapper());

    @Test
    void excludesEvidenceFreeRefusalCasesFromRetrievalMetrics() {
        List<RagEvalCaseDO> cases = List.of(
                evalCase("case-1", "[\"制度A\",\"制度B\"]", false),
                evalCase("case-2", "[\"制度C\"]", false),
                evalCase("case-3", "[]", true));
        List<RagEvalCaseResultDO> results = List.of(
                result("case-1", 0.5, 1.0, true, 80),
                result("case-2", 1.0, 0.0, false, 90),
                result("case-3", 0.0, 0.0, false, 60));

        Metrics metrics = calculator.calculate(results, cases);

        assertThat(metrics.recallAtK()).isEqualTo(0.75);
        assertThat(metrics.mrr()).isEqualTo(0.5);
        assertThat(metrics.sourceHitRate()).isEqualTo(0.5);
        assertThat(metrics.evidenceRefusalRate()).isEqualTo(1.0);
        assertThat(metrics.averageLatencyMs()).isEqualTo(76.6667);
        assertThat(metrics.p95LatencyMs()).isEqualTo(90);
    }

    @Test
    void reportsZeroRetrievalMetricsWhenDatasetHasNoEvidenceLabels() {
        Metrics metrics = calculator.calculate(
                List.of(result("case-1", 0.0, 0.0, false, 10)),
                List.of(evalCase("case-1", "[]", true)));

        assertThat(metrics.recallAtK()).isZero();
        assertThat(metrics.mrr()).isZero();
        assertThat(metrics.sourceHitRate()).isZero();
    }

    private RagEvalCaseDO evalCase(String id, String expectedSources, boolean shouldRefuse) {
        return RagEvalCaseDO.builder()
                .id(id)
                .expectedSourcesJson(expectedSources)
                .shouldRefuse(shouldRefuse)
                .build();
    }

    private RagEvalCaseResultDO result(String caseId, double recall, double reciprocalRank,
                                       boolean sourceHit, long latency) {
        return RagEvalCaseResultDO.builder()
                .caseId(caseId)
                .intentCorrect(true)
                .recallAtK(recall)
                .reciprocalRank(reciprocalRank)
                .sourceHit(sourceHit)
                .toolCorrect(true)
                .refusalCorrect(true)
                .latencyMs(latency)
                .build();
    }
}
