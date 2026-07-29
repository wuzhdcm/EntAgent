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
import com.nageoffer.ai.ragent.framework.exception.ClientException;
import com.nageoffer.ai.ragent.rag.evaluation.controller.vo.RagEvaluationModels.Metrics;
import com.nageoffer.ai.ragent.rag.evaluation.dao.entity.RagEvalCaseDO;
import com.nageoffer.ai.ragent.rag.evaluation.dao.entity.RagEvalCaseResultDO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class RagEvaluationMetricsCalculator {
    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() { };

    private final ObjectMapper objectMapper;

    public Metrics calculate(List<RagEvalCaseResultDO> results, List<RagEvalCaseDO> cases) {
        if (results.isEmpty()) {
            return new Metrics(0, 0, 0, 0, 0, 0, 0, 0);
        }

        Map<String, RagEvalCaseDO> caseMap = new HashMap<>();
        cases.forEach(item -> caseMap.put(item.getId(), item));
        List<RagEvalCaseResultDO> evidenceCases = results.stream()
                .filter(item -> hasExpectedSources(requireCase(caseMap, item)))
                .toList();
        List<RagEvalCaseResultDO> refusalCases = results.stream()
                .filter(item -> Boolean.TRUE.equals(requireCase(caseMap, item).getShouldRefuse()))
                .toList();

        double intentAccuracy = ratio(results.stream()
                .filter(item -> Boolean.TRUE.equals(item.getIntentCorrect())).count(), results.size());
        double recallAtK = evidenceCases.isEmpty() ? 0 : round(evidenceCases.stream()
                .mapToDouble(RagEvalCaseResultDO::getRecallAtK).average().orElse(0));
        double mrr = evidenceCases.isEmpty() ? 0 : round(evidenceCases.stream()
                .mapToDouble(RagEvalCaseResultDO::getReciprocalRank).average().orElse(0));
        double sourceHitRate = evidenceCases.isEmpty() ? 0 : ratio(evidenceCases.stream()
                .filter(item -> Boolean.TRUE.equals(item.getSourceHit())).count(), evidenceCases.size());
        double toolAccuracy = ratio(results.stream()
                .filter(item -> Boolean.TRUE.equals(item.getToolCorrect())).count(), results.size());
        double refusalRate = refusalCases.isEmpty() ? 1.0 : ratio(refusalCases.stream()
                .filter(item -> Boolean.TRUE.equals(item.getRefusalCorrect())).count(), refusalCases.size());
        double averageLatency = round(results.stream()
                .mapToLong(RagEvalCaseResultDO::getLatencyMs).average().orElse(0));
        List<Long> latencies = results.stream().map(RagEvalCaseResultDO::getLatencyMs).sorted().toList();
        int p95Index = Math.max(0, (int) Math.ceil(latencies.size() * 0.95) - 1);
        return new Metrics(intentAccuracy, recallAtK, mrr, sourceHitRate, toolAccuracy, refusalRate,
                averageLatency, latencies.get(p95Index));
    }

    private boolean hasExpectedSources(RagEvalCaseDO evalCase) {
        try {
            List<String> sources = objectMapper.readValue(evalCase.getExpectedSourcesJson(), STRING_LIST);
            return !sources.isEmpty();
        } catch (JsonProcessingException ex) {
            throw new ClientException("评测预期来源无法解析: " + ex.getOriginalMessage());
        }
    }

    private RagEvalCaseDO requireCase(Map<String, RagEvalCaseDO> caseMap, RagEvalCaseResultDO result) {
        RagEvalCaseDO evalCase = caseMap.get(result.getCaseId());
        if (evalCase == null) {
            throw new ClientException("评测结果引用的用例不存在: " + result.getCaseId());
        }
        return evalCase;
    }

    private double ratio(long numerator, long denominator) {
        return denominator == 0 ? 0 : round((double) numerator / denominator);
    }

    private double round(double value) {
        return BigDecimal.valueOf(value).setScale(4, RoundingMode.HALF_UP).doubleValue();
    }
}
