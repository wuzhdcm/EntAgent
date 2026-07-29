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
import com.nageoffer.ai.ragent.rag.config.SearchChannelProperties;
import com.nageoffer.ai.ragent.rag.core.retrieval.channel.SearchChannelResult;
import com.nageoffer.ai.ragent.rag.core.retrieval.channel.SearchContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 在元数据富化后限制单文档 Chunk 数量，降低单一来源挤占最终上下文的风险。
 */
@Component
@RequiredArgsConstructor
public class SourceDiversityPostProcessor implements SearchResultPostProcessor {

    private final SearchChannelProperties searchProperties;
    private final SourceDiversitySelector selector;

    @Override
    public String getName() {
        return "SourceDiversity";
    }

    @Override
    public int getOrder() {
        return 30;
    }

    @Override
    public boolean isEnabled(SearchContext context) {
        return searchProperties.getFusion().getSourceDiversity().isEnabled();
    }

    @Override
    public List<RetrievedChunk> process(List<RetrievedChunk> chunks,
                                        List<SearchChannelResult> results,
                                        SearchContext context) {
        SearchChannelProperties.SourceDiversity config =
                searchProperties.getFusion().getSourceDiversity();
        return selector.select(chunks, context.getBudget().contextTopK(), config.getMaxChunksPerDocument());
    }
}
