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

import cn.hutool.core.util.StrUtil;
import com.nageoffer.ai.ragent.framework.convention.RetrievedChunk;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 按原相关性顺序限制单文档 Chunk 数量，并在来源不足时按原顺序回填。
 */
@Component
public class SourceDiversitySelector {

    public List<RetrievedChunk> select(List<RetrievedChunk> candidates, int topK, int maxPerDocument) {
        if (candidates == null || candidates.isEmpty() || topK <= 0) {
            return List.of();
        }
        if (maxPerDocument <= 0) {
            throw new IllegalArgumentException("maxPerDocument 必须为正数");
        }

        int limit = Math.min(topK, candidates.size());
        List<RetrievedChunk> selected = new ArrayList<>(limit);
        Set<RetrievedChunk> selectedInstances = Collections.newSetFromMap(new IdentityHashMap<>());
        Map<String, Integer> counts = new HashMap<>();

        for (RetrievedChunk chunk : candidates) {
            String sourceKey = sourceKey(chunk);
            if (sourceKey != null && counts.getOrDefault(sourceKey, 0) >= maxPerDocument) {
                continue;
            }
            selected.add(chunk);
            selectedInstances.add(chunk);
            if (sourceKey != null) {
                counts.merge(sourceKey, 1, Integer::sum);
            }
            if (selected.size() == limit) {
                return selected;
            }
        }

        for (RetrievedChunk chunk : candidates) {
            if (!selectedInstances.contains(chunk)) {
                selected.add(chunk);
                if (selected.size() == limit) {
                    break;
                }
            }
        }
        return selected;
    }

    private String sourceKey(RetrievedChunk chunk) {
        if (chunk == null) {
            return null;
        }
        if (StrUtil.isNotBlank(chunk.getDocId())) {
            return "id:" + chunk.getDocId();
        }
        if (StrUtil.isNotBlank(chunk.getDocName())) {
            return "name:" + chunk.getDocName();
        }
        return null;
    }
}
