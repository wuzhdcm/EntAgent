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

import com.nageoffer.ai.ragent.rag.evaluation.controller.request.RagEvaluationRunRequest;
import com.nageoffer.ai.ragent.rag.evaluation.dao.entity.RagEvalCaseDO;

import java.util.List;

/**
 * Executes one evaluation case through the request-chain contract.
 * Model inference and retrieval are replaceable boundaries so offline runs do not need API keys.
 */
public interface RagEvaluationRequestChain {
    boolean supports(String mode);

    EvaluationResult execute(RagEvalCaseDO evalCase, RagEvaluationRunRequest config);

    record EvaluationResult(String actualIntent, String actualTool, boolean refused,
                            List<String> retrievedSources, long latencyMs,
                            boolean intentCorrect, double recallAtK, boolean sourceHit,
                            double reciprocalRank, boolean toolCorrect, boolean refusalCorrect, int candidateCount,
                            List<String> executedStages) {
    }
}
