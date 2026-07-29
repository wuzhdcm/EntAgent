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

package com.nageoffer.ai.ragent.rag.mcp.governance;

import com.nageoffer.ai.ragent.infra.chat.LLMService;
import com.nageoffer.ai.ragent.rag.core.mcp.LLMMcpParameterExtractor;
import com.nageoffer.ai.ragent.rag.core.mcp.McpExtractionResult;
import com.nageoffer.ai.ragent.rag.core.prompt.PromptTemplateLoader;
import io.modelcontextprotocol.spec.McpSchema.JsonSchema;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class McpMissingParameterClarificationTest {
    @Test
    void classifiesMissingRequiredTicketFieldsAsClarification() {
        LLMService llmService = mock(LLMService.class);
        PromptTemplateLoader promptLoader = mock(PromptTemplateLoader.class);
        when(promptLoader.load(anyString())).thenReturn("extract parameters");
        when(promptLoader.render(anyString(), anyMap())).thenReturn("ticket request");
        when(llmService.chat(any())).thenReturn("{\"title\":\"VPN 无法连接\"}");
        LLMMcpParameterExtractor extractor = new LLMMcpParameterExtractor(llmService, promptLoader);

        McpExtractionResult result = extractor.extractParameters("帮我创建 VPN 工单", ticketTool());

        assertThat(result.status()).isEqualTo(McpExtractionResult.Status.NEED_CLARIFICATION);
        assertThat(result.missingRequired()).containsExactlyInAnyOrder("description", "priority");
        assertThat(result.params()).containsEntry("title", "VPN 无法连接");
    }

    @Test
    void rejectsModelInventedValuesWithoutExplicitUserEvidence() {
        LLMService llmService = mock(LLMService.class);
        PromptTemplateLoader promptLoader = promptLoader();
        when(llmService.chat(any())).thenReturn(
                "{\"title\":\"VPN 无法连接\",\"description\":\"VPN 无法连接\",\"priority\":\"MEDIUM\"}");
        LLMMcpParameterExtractor extractor = new LLMMcpParameterExtractor(llmService, promptLoader);

        McpExtractionResult result = extractor.extractParameters(
                "帮我创建一个 VPN 无法连接的 IT 工单。", ticketToolWithEvidenceMarkers());

        assertThat(result.status()).isEqualTo(McpExtractionResult.Status.NEED_CLARIFICATION);
        assertThat(result.missingRequired()).containsExactlyInAnyOrder("description", "priority");
        assertThat(result.params()).containsEntry("title", "VPN 无法连接")
                .doesNotContainKeys("description", "priority");
    }

    @Test
    void acceptsWriteParametersWhenUserProvidesExplicitEvidence() {
        LLMService llmService = mock(LLMService.class);
        PromptTemplateLoader promptLoader = promptLoader();
        when(llmService.chat(any())).thenReturn(
                "{\"title\":\"VPN无法连接\",\"description\":\"远程办公时VPN连接失败\",\"priority\":\"HIGH\"}");
        LLMMcpParameterExtractor extractor = new LLMMcpParameterExtractor(llmService, promptLoader);

        McpExtractionResult result = extractor.extractParameters(
                "标题是VPN无法连接，描述是远程办公时VPN连接失败，优先级为HIGH。",
                ticketToolWithEvidenceMarkers());

        assertThat(result.status()).isEqualTo(McpExtractionResult.Status.SUCCESS);
        assertThat(result.params()).containsEntry("priority", "HIGH")
                .containsEntry("description", "远程办公时VPN连接失败");
    }

    @Test
    void acceptsValueEvidenceAfterQueryRewriteRemovesFieldLabels() {
        LLMService llmService = mock(LLMService.class);
        PromptTemplateLoader promptLoader = promptLoader();
        when(llmService.chat(any())).thenReturn(
                "{\"title\":\"邮箱无法登录\",\"description\":\"新员工首次登录提示账号不存在\",\"priority\":\"HIGH\"}");
        LLMMcpParameterExtractor extractor = new LLMMcpParameterExtractor(llmService, promptLoader);

        McpExtractionResult result = extractor.extractParameters(
                "创建IT服务工单 邮箱无法登录 新员工首次登录提示账号不存在 优先级HIGH",
                ticketToolWithEvidenceMarkers());

        assertThat(result.status()).isEqualTo(McpExtractionResult.Status.SUCCESS);
        assertThat(result.params()).containsEntry("description", "新员工首次登录提示账号不存在");
    }

    private Tool ticketTool() {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("title", Map.of("type", "string"));
        fields.put("description", Map.of("type", "string"));
        fields.put("priority", Map.of("type", "string", "enum", List.of("LOW", "MEDIUM", "HIGH")));
        return Tool.builder()
                .name("create_it_ticket")
                .description("create ticket")
                .inputSchema(new JsonSchema(
                        "object", fields, List.of("title", "description", "priority"), null, null, null))
                .build();
    }

    private Tool ticketToolWithEvidenceMarkers() {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("title", Map.of("type", "string"));
        fields.put("description", Map.of(
                "type", "string",
                "x-ragent-explicit-markers", List.of("描述", "故障现象", "影响范围", "已尝试"),
                "x-ragent-distinct-from", "title"));
        fields.put("priority", Map.of(
                "type", "string",
                "enum", List.of("LOW", "MEDIUM", "HIGH"),
                "x-ragent-explicit-markers", List.of("优先级", "LOW", "MEDIUM", "HIGH", "低优先", "中优先", "高优先")));
        return Tool.builder()
                .name("create_it_ticket")
                .description("create ticket")
                .inputSchema(new JsonSchema(
                        "object", fields, List.of("title", "description", "priority"), null, null, null))
                .build();
    }

    private PromptTemplateLoader promptLoader() {
        PromptTemplateLoader promptLoader = mock(PromptTemplateLoader.class);
        when(promptLoader.load(anyString())).thenReturn("extract parameters");
        when(promptLoader.render(anyString(), anyMap())).thenReturn("ticket request");
        return promptLoader;
    }
}
