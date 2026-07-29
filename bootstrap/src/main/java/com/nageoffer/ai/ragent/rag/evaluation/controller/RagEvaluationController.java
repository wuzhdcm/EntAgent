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

package com.nageoffer.ai.ragent.rag.evaluation.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.nageoffer.ai.ragent.framework.convention.Result;
import com.nageoffer.ai.ragent.framework.web.Results;
import com.nageoffer.ai.ragent.rag.evaluation.controller.request.RagEvaluationRunRequest;
import com.nageoffer.ai.ragent.rag.evaluation.controller.vo.RagEvaluationModels.Comparison;
import com.nageoffer.ai.ragent.rag.evaluation.controller.vo.RagEvaluationModels.Dataset;
import com.nageoffer.ai.ragent.rag.evaluation.controller.vo.RagEvaluationModels.Run;
import com.nageoffer.ai.ragent.rag.evaluation.controller.vo.RagEvaluationModels.RunDetail;
import com.nageoffer.ai.ragent.rag.evaluation.service.RagEvaluationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/admin/rag-evaluations")
public class RagEvaluationController {
    private final RagEvaluationService evaluationService;

    @GetMapping("/datasets")
    public Result<List<Dataset>> datasets() {
        StpUtil.checkRole("admin");
        return Results.success(evaluationService.listDatasets());
    }

    @PostMapping("/runs")
    public Result<Run> run(@RequestBody RagEvaluationRunRequest request) {
        StpUtil.checkRole("admin");
        return Results.success(evaluationService.run(request));
    }

    @GetMapping("/runs")
    public Result<List<Run>> runs() {
        StpUtil.checkRole("admin");
        return Results.success(evaluationService.listRuns());
    }

    @GetMapping("/runs/{runId}")
    public Result<RunDetail> detail(@PathVariable String runId) {
        StpUtil.checkRole("admin");
        return Results.success(evaluationService.getRun(runId));
    }

    @GetMapping("/runs/compare")
    public Result<Comparison> compare(@RequestParam String baselineRunId,
                                      @RequestParam String candidateRunId) {
        StpUtil.checkRole("admin");
        return Results.success(evaluationService.compare(baselineRunId, candidateRunId));
    }
}
