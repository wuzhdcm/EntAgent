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

package com.nageoffer.ai.ragent.rag.evaluation.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nageoffer.ai.ragent.framework.context.UserContext;
import com.nageoffer.ai.ragent.framework.exception.ClientException;
import com.nageoffer.ai.ragent.rag.evaluation.controller.request.RagEvaluationRunRequest;
import com.nageoffer.ai.ragent.rag.evaluation.controller.vo.RagEvaluationModels.CaseResult;
import com.nageoffer.ai.ragent.rag.evaluation.controller.vo.RagEvaluationModels.Comparison;
import com.nageoffer.ai.ragent.rag.evaluation.controller.vo.RagEvaluationModels.Dataset;
import com.nageoffer.ai.ragent.rag.evaluation.controller.vo.RagEvaluationModels.MetricDelta;
import com.nageoffer.ai.ragent.rag.evaluation.controller.vo.RagEvaluationModels.Metrics;
import com.nageoffer.ai.ragent.rag.evaluation.controller.vo.RagEvaluationModels.Run;
import com.nageoffer.ai.ragent.rag.evaluation.controller.vo.RagEvaluationModels.RunDetail;
import com.nageoffer.ai.ragent.rag.evaluation.core.RagEvaluationMetricsCalculator;
import com.nageoffer.ai.ragent.rag.evaluation.core.RagEvaluationRequestChain.EvaluationResult;
import com.nageoffer.ai.ragent.rag.evaluation.core.RagEvaluationRequestChainRouter;
import com.nageoffer.ai.ragent.rag.evaluation.dao.entity.RagEvalCaseDO;
import com.nageoffer.ai.ragent.rag.evaluation.dao.entity.RagEvalCaseResultDO;
import com.nageoffer.ai.ragent.rag.evaluation.dao.entity.RagEvalDatasetDO;
import com.nageoffer.ai.ragent.rag.evaluation.dao.entity.RagEvalRunDO;
import com.nageoffer.ai.ragent.rag.evaluation.dao.mapper.RagEvalCaseMapper;
import com.nageoffer.ai.ragent.rag.evaluation.dao.mapper.RagEvalCaseResultMapper;
import com.nageoffer.ai.ragent.rag.evaluation.dao.mapper.RagEvalDatasetMapper;
import com.nageoffer.ai.ragent.rag.evaluation.dao.mapper.RagEvalRunMapper;
import com.nageoffer.ai.ragent.rag.evaluation.service.RagEvaluationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class RagEvaluationServiceImpl implements RagEvaluationService {
    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() { };
    private static final TypeReference<Map<String, Object>> OBJECT_MAP = new TypeReference<>() { };

    private final RagEvalDatasetMapper datasetMapper;
    private final RagEvalCaseMapper caseMapper;
    private final RagEvalRunMapper runMapper;
    private final RagEvalCaseResultMapper resultMapper;
    private final RagEvaluationRequestChainRouter requestChainRouter;
    private final RagEvaluationMetricsCalculator metricsCalculator;
    private final ObjectMapper objectMapper;

    @Override
    public List<Dataset> listDatasets() {
        return datasetMapper.selectList(Wrappers.lambdaQuery(RagEvalDatasetDO.class)
                        .eq(RagEvalDatasetDO::getEnabled, true)
                        .orderByDesc(RagEvalDatasetDO::getCreateTime))
                .stream()
                .map(item -> new Dataset(item.getId(), item.getName(), item.getDescription(), item.getVersion(),
                        Math.toIntExact(caseMapper.selectCount(Wrappers.lambdaQuery(RagEvalCaseDO.class)
                                .eq(RagEvalCaseDO::getDatasetId, item.getId())))))
                .toList();
    }

    @Override
    public Run run(RagEvaluationRunRequest request) {
        validate(request);
        RagEvalDatasetDO dataset = datasetMapper.selectById(request.getDatasetId());
        if (dataset == null || !Boolean.TRUE.equals(dataset.getEnabled())) {
            throw new ClientException("评测数据集不存在或未启用");
        }
        List<RagEvalCaseDO> cases = caseMapper.selectList(Wrappers.lambdaQuery(RagEvalCaseDO.class)
                .eq(RagEvalCaseDO::getDatasetId, request.getDatasetId())
                .orderByAsc(RagEvalCaseDO::getSortOrder)
                .orderByAsc(RagEvalCaseDO::getId));
        if (cases.isEmpty()) {
            throw new ClientException("评测数据集没有可执行用例");
        }

        Date startedAt = new Date();
        RagEvalRunDO run = RagEvalRunDO.builder()
                .datasetId(dataset.getId())
                .name(blankToDefault(request.getName(), dataset.getName() + " 回归"))
                .mode(request.getMode().toUpperCase())
                .configJson(write(request))
                .status("RUNNING")
                .caseCount(cases.size())
                .createdBy(UserContext.getUsername())
                .startedAt(startedAt)
                .build();
        runMapper.insert(run);

        try {
            List<RagEvalCaseResultDO> results = new ArrayList<>(cases.size());
            for (RagEvalCaseDO evalCase : cases) {
                EvaluationResult evaluated = requestChainRouter.route(request.getMode()).execute(evalCase, request);
                RagEvalCaseResultDO result = toResult(run.getId(), evalCase, evaluated);
                resultMapper.insert(result);
                results.add(result);
            }
            Metrics metrics = metricsCalculator.calculate(results, cases);
            applyMetrics(run, metrics);
            run.setStatus("SUCCESS");
            run.setCompletedAt(new Date());
            runMapper.updateById(run);
            return toRun(run);
        } catch (RuntimeException ex) {
            run.setStatus("FAILED");
            run.setErrorMessage(limit(ex.getMessage(), 1000));
            run.setCompletedAt(new Date());
            runMapper.updateById(run);
            throw ex;
        }
    }

    @Override
    public List<Run> listRuns() {
        return runMapper.selectList(Wrappers.lambdaQuery(RagEvalRunDO.class)
                        .orderByDesc(RagEvalRunDO::getStartedAt)
                        .last("limit 50"))
                .stream().map(this::toRun).toList();
    }

    @Override
    public RunDetail getRun(String runId) {
        RagEvalRunDO run = requireRun(runId);
        List<RagEvalCaseResultDO> results = resultMapper.selectList(
                Wrappers.lambdaQuery(RagEvalCaseResultDO.class)
                        .eq(RagEvalCaseResultDO::getRunId, runId)
                        .orderByAsc(RagEvalCaseResultDO::getCreateTime));
        Map<String, RagEvalCaseDO> caseMap = new HashMap<>();
        if (!results.isEmpty()) {
            caseMapper.selectBatchIds(results.stream().map(RagEvalCaseResultDO::getCaseId).toList())
                    .forEach(item -> caseMap.put(item.getId(), item));
        }
        List<CaseResult> views = results.stream()
                .map(item -> toCaseResult(item, caseMap.get(item.getCaseId())))
                .toList();
        return new RunDetail(toRun(run), views);
    }

    @Override
    public Comparison compare(String baselineRunId, String candidateRunId) {
        Run baseline = toRun(requireSuccessfulRun(baselineRunId));
        Run candidate = toRun(requireSuccessfulRun(candidateRunId));
        Map<String, MetricDelta> deltas = new LinkedHashMap<>();
        putDelta(deltas, "intentAccuracy", baseline.metrics().intentAccuracy(), candidate.metrics().intentAccuracy());
        putDelta(deltas, "recallAtK", baseline.metrics().recallAtK(), candidate.metrics().recallAtK());
        putDelta(deltas, "mrr", baseline.metrics().mrr(), candidate.metrics().mrr());
        putDelta(deltas, "sourceHitRate", baseline.metrics().sourceHitRate(), candidate.metrics().sourceHitRate());
        putDelta(deltas, "toolSelectionAccuracy", baseline.metrics().toolSelectionAccuracy(), candidate.metrics().toolSelectionAccuracy());
        putDelta(deltas, "evidenceRefusalRate", baseline.metrics().evidenceRefusalRate(), candidate.metrics().evidenceRefusalRate());
        putDelta(deltas, "averageLatencyMs", baseline.metrics().averageLatencyMs(), candidate.metrics().averageLatencyMs());
        putDelta(deltas, "p95LatencyMs", baseline.metrics().p95LatencyMs(), candidate.metrics().p95LatencyMs());
        return new Comparison(baselineRunId, candidateRunId, deltas);
    }

    private RagEvalCaseResultDO toResult(String runId, RagEvalCaseDO evalCase, EvaluationResult evaluated) {
        return RagEvalCaseResultDO.builder()
                .runId(runId)
                .caseId(evalCase.getId())
                .actualIntent(evaluated.actualIntent())
                .actualTool(evaluated.actualTool())
                .refused(evaluated.refused())
                .retrievedSourcesJson(write(evaluated.retrievedSources()))
                .latencyMs(evaluated.latencyMs())
                .intentCorrect(evaluated.intentCorrect())
                .recallAtK(evaluated.recallAtK())
                .reciprocalRank(evaluated.reciprocalRank())
                .sourceHit(evaluated.sourceHit())
                .toolCorrect(evaluated.toolCorrect())
                .refusalCorrect(evaluated.refusalCorrect())
                .detailJson(write(Map.of(
                        "candidateCountAfterThreshold", evaluated.candidateCount(),
                        "executedStages", evaluated.executedStages())))
                .build();
    }

    private void applyMetrics(RagEvalRunDO run, Metrics metrics) {
        run.setIntentAccuracy(metrics.intentAccuracy());
        run.setRecallAtK(metrics.recallAtK());
        run.setMrr(metrics.mrr());
        run.setSourceHitRate(metrics.sourceHitRate());
        run.setToolSelectionAccuracy(metrics.toolSelectionAccuracy());
        run.setEvidenceRefusalRate(metrics.evidenceRefusalRate());
        run.setAverageLatencyMs(metrics.averageLatencyMs());
        run.setP95LatencyMs(metrics.p95LatencyMs());
    }

    private Run toRun(RagEvalRunDO run) {
        Metrics metrics = new Metrics(value(run.getIntentAccuracy()), value(run.getRecallAtK()), value(run.getMrr()),
                value(run.getSourceHitRate()), value(run.getToolSelectionAccuracy()),
                value(run.getEvidenceRefusalRate()), value(run.getAverageLatencyMs()),
                run.getP95LatencyMs() == null ? 0 : run.getP95LatencyMs());
        return new Run(run.getId(), run.getDatasetId(), run.getName(), run.getMode(), run.getStatus(),
                run.getCaseCount() == null ? 0 : run.getCaseCount(), metrics,
                read(run.getConfigJson(), OBJECT_MAP), run.getErrorMessage(), run.getCreatedBy(),
                run.getStartedAt(), run.getCompletedAt());
    }

    private CaseResult toCaseResult(RagEvalCaseResultDO result, RagEvalCaseDO evalCase) {
        if (evalCase == null) {
            throw new ClientException("评测结果引用的用例不存在: " + result.getCaseId());
        }
        return new CaseResult(result.getId(), evalCase.getId(), evalCase.getCategory(), evalCase.getQuestion(),
                evalCase.getExpectedKnowledgeBase(), evalCase.getExpectedDocument(),
                evalCase.getExpectedIntent(), result.getActualIntent(), evalCase.getExpectedTool(),
                result.getActualTool(), Boolean.TRUE.equals(evalCase.getShouldRefuse()),
                Boolean.TRUE.equals(result.getRefused()), read(evalCase.getExpectedSourcesJson(), STRING_LIST),
                read(result.getRetrievedSourcesJson(), STRING_LIST), Boolean.TRUE.equals(result.getIntentCorrect()),
                value(result.getRecallAtK()), value(result.getReciprocalRank()), Boolean.TRUE.equals(result.getSourceHit()),
                Boolean.TRUE.equals(result.getToolCorrect()), Boolean.TRUE.equals(result.getRefusalCorrect()),
                result.getLatencyMs() == null ? 0 : result.getLatencyMs());
    }

    private void validate(RagEvaluationRunRequest request) {
        if (request == null || request.getDatasetId() == null || request.getDatasetId().isBlank()) {
            throw new ClientException("datasetId 不能为空");
        }
        if (!"MOCK".equalsIgnoreCase(request.getMode())) {
            throw new ClientException("当前可复现评测仅支持 MOCK 模式");
        }
        if (request.getRetrievalMode() == null
                || !List.of("VECTOR_ONLY", "HYBRID").contains(request.getRetrievalMode().toUpperCase())) {
            throw new ClientException("retrievalMode 仅支持 VECTOR_ONLY 或 HYBRID");
        }
        if (request.getTopK() == null || request.getTopK() <= 0 || request.getTopK() > 50) {
            throw new ClientException("topK 必须在 1 到 50 之间");
        }
        if (request.getRrfK() == null || request.getRrfK() <= 0) {
            throw new ClientException("rrfK 必须为正数");
        }
        if (request.getRerankThreshold() == null || request.getRerankThreshold() < 0
                || request.getRerankThreshold() > 1) {
            throw new ClientException("rerankThreshold 必须在 0 到 1 之间");
        }
        if (request.getVectorWeight() == null || request.getVectorWeight() < 0
                || request.getKeywordWeight() == null || request.getKeywordWeight() < 0) {
            throw new ClientException("检索通道权重不能为负数");
        }
        if (Boolean.TRUE.equals(request.getSourceDiversityEnabled())
                && (request.getMaxChunksPerDocument() == null || request.getMaxChunksPerDocument() <= 0)) {
            throw new ClientException("启用来源多样性时 maxChunksPerDocument 必须为正数");
        }
    }

    private RagEvalRunDO requireRun(String runId) {
        RagEvalRunDO run = runMapper.selectById(runId);
        if (run == null) {
            throw new ClientException("评测运行不存在");
        }
        return run;
    }

    private RagEvalRunDO requireSuccessfulRun(String runId) {
        RagEvalRunDO run = requireRun(runId);
        if (!"SUCCESS".equals(run.getStatus())) {
            throw new ClientException("仅支持比较已成功的评测运行");
        }
        return run;
    }

    private void putDelta(Map<String, MetricDelta> target, String name, double baseline, double candidate) {
        target.put(name, new MetricDelta(baseline, candidate, round(candidate - baseline)));
    }

    private double round(double value) {
        return BigDecimal.valueOf(value).setScale(4, RoundingMode.HALF_UP).doubleValue();
    }

    private double value(Double value) {
        return value == null ? 0 : value;
    }

    private String blankToDefault(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value.trim();
    }

    private String limit(String value, int length) {
        if (value == null || value.length() <= length) {
            return value;
        }
        return value.substring(0, length);
    }

    private String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new ClientException("评测快照序列化失败: " + ex.getOriginalMessage());
        }
    }

    private <T> T read(String value, TypeReference<T> type) {
        if (value == null || value.isBlank()) {
            try {
                return objectMapper.readValue(type.getType().equals(OBJECT_MAP.getType()) ? "{}" : "[]", type);
            } catch (JsonProcessingException ex) {
                throw new ClientException("评测快照默认值解析失败");
            }
        }
        try {
            return objectMapper.readValue(value, type);
        } catch (JsonProcessingException ex) {
            throw new ClientException("评测快照解析失败: " + ex.getOriginalMessage());
        }
    }
}
