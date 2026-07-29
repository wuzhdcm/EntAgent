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

package com.nageoffer.ai.ragent.rag.evaluation.controller.vo;

import java.util.Date;
import java.util.List;
import java.util.Map;

public final class RagEvaluationModels {
    private RagEvaluationModels() {
    }

    public record Dataset(String id, String name, String description, String version, int caseCount) {
    }

    public record Metrics(double intentAccuracy, double recallAtK, double mrr, double sourceHitRate,
                          double toolSelectionAccuracy, double evidenceRefusalRate,
                          double averageLatencyMs, long p95LatencyMs) {
    }

    public record Run(String id, String datasetId, String name, String mode, String status,
                      int caseCount, Metrics metrics, Map<String, Object> config,
                      String errorMessage, String createdBy, Date startedAt, Date completedAt) {
    }

    public record CaseResult(String id, String caseId, String category, String question,
                             String expectedKnowledgeBase, String expectedDocument,
                             String expectedIntent, String actualIntent, String expectedTool,
                             String actualTool, boolean shouldRefuse, boolean refused,
                             List<String> expectedSources, List<String> retrievedSources,
                             boolean intentCorrect, double recallAtK, double reciprocalRank, boolean sourceHit,
                             boolean toolCorrect, boolean refusalCorrect, long latencyMs) {
    }

    public record RunDetail(Run run, List<CaseResult> results) {
    }

    public record MetricDelta(double baseline, double candidate, double delta) {
    }

    public record Comparison(String baselineRunId, String candidateRunId,
                             Map<String, MetricDelta> metrics) {
    }
}
