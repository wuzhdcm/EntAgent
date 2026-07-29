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

package com.nageoffer.ai.ragent.rag.core.retrieval;

import com.nageoffer.ai.ragent.rag.config.SearchChannelProperties;
import com.nageoffer.ai.ragent.rag.core.intent.IntentNode;
import com.nageoffer.ai.ragent.rag.core.intent.NodeScore;
import com.nageoffer.ai.ragent.rag.core.mcp.McpParameterExtractor;
import com.nageoffer.ai.ragent.rag.core.mcp.McpToolRegistry;
import com.nageoffer.ai.ragent.rag.core.prompt.ContextFormatter;
import com.nageoffer.ai.ragent.rag.core.prompt.PromptTemplateLoader;
import com.nageoffer.ai.ragent.rag.dto.SubQuestionIntent;
import com.nageoffer.ai.ragent.rag.enums.IntentKind;
import com.nageoffer.ai.ragent.rag.mcp.governance.McpGovernanceService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class RetrievalEngineRoutingTest {

    @Test
    void pureMcpIntentDoesNotRetrieveKnowledge() {
        MultiChannelRetrievalEngine knowledgeRetrieval = mock(MultiChannelRetrievalEngine.class);
        McpToolRegistry toolRegistry = mock(McpToolRegistry.class);
        RetrievalEngine engine = engine(knowledgeRetrieval, toolRegistry);

        engine.retrieve(List.of(subQuestion(mcpNode())));

        verify(knowledgeRetrieval, never()).retrieveKnowledgeChannels(any(), any());
        verify(toolRegistry).getExecutor("create_it_ticket");
    }

    @Test
    void noRecognizedIntentRetainsGlobalKnowledgeFallback() {
        MultiChannelRetrievalEngine knowledgeRetrieval = mock(MultiChannelRetrievalEngine.class);
        RetrievalEngine engine = engine(knowledgeRetrieval, mock(McpToolRegistry.class));

        engine.retrieve(List.of(new SubQuestionIntent("无法判断的问题", List.of())));

        verify(knowledgeRetrieval).retrieveKnowledgeChannels(any(), any());
    }

    @Test
    void mixedKbAndMcpIntentRunsBothPaths() {
        MultiChannelRetrievalEngine knowledgeRetrieval = mock(MultiChannelRetrievalEngine.class);
        McpToolRegistry toolRegistry = mock(McpToolRegistry.class);
        RetrievalEngine engine = engine(knowledgeRetrieval, toolRegistry);

        engine.retrieve(List.of(new SubQuestionIntent("查询制度并创建工单", List.of(
                NodeScore.builder().node(kbNode()).score(0.9).build(),
                NodeScore.builder().node(mcpNode()).score(0.9).build()))));

        verify(knowledgeRetrieval).retrieveKnowledgeChannels(any(), any());
        verify(toolRegistry).getExecutor("create_it_ticket");
    }

    private RetrievalEngine engine(MultiChannelRetrievalEngine knowledgeRetrieval,
                                   McpToolRegistry toolRegistry) {
        return new RetrievalEngine(
                new SearchChannelProperties(),
                mock(ContextFormatter.class),
                mock(PromptTemplateLoader.class),
                mock(McpParameterExtractor.class),
                toolRegistry,
                mock(McpGovernanceService.class),
                knowledgeRetrieval,
                Runnable::run,
                Runnable::run);
    }

    private SubQuestionIntent subQuestion(IntentNode node) {
        return new SubQuestionIntent("创建 IT 工单", List.of(
                NodeScore.builder().node(node).score(0.95).build()));
    }

    private IntentNode mcpNode() {
        return IntentNode.builder()
                .id("it_ticket_create")
                .kind(IntentKind.MCP)
                .mcpToolId("create_it_ticket")
                .build();
    }

    private IntentNode kbNode() {
        return IntentNode.builder()
                .id("enterprise_knowledge")
                .kind(IntentKind.KB)
                .collectionName("enterprise_demo")
                .build();
    }
}
