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

package com.nageoffer.ai.ragent.rag.mcp.ticket;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.nageoffer.ai.ragent.framework.context.UserContext;
import com.nageoffer.ai.ragent.rag.core.mcp.McpToolExecutor;
import com.nageoffer.ai.ragent.rag.mcp.ticket.dao.entity.ItServiceTicketDO;
import com.nageoffer.ai.ragent.rag.mcp.ticket.dao.mapper.ItServiceTicketMapper;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.JsonSchema;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class CreateItTicketMcpExecutor implements McpToolExecutor {
    public static final String TOOL_NAME = "create_it_ticket";

    private final ItServiceTicketMapper ticketMapper;

    @Override
    public Tool getToolDefinition() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("title", Map.of("type", "string", "description", "工单标题"));
        properties.put("description", Map.of(
                "type", "string",
                "description", "故障现象、影响范围和已尝试操作",
                "x-ragent-explicit-markers", List.of("描述", "故障现象", "影响范围", "已尝试"),
                "x-ragent-distinct-from", "title"));
        properties.put("priority", Map.of(
                "type", "string",
                "description", "优先级",
                "enum", List.of("LOW", "MEDIUM", "HIGH"),
                "x-ragent-explicit-markers", List.of(
                        "优先级", "LOW", "MEDIUM", "HIGH", "低优先", "中优先", "高优先")));
        properties.put("requestId", Map.of("type", "string", "description", "治理层注入的幂等请求号"));
        JsonSchema schema = new JsonSchema(
                "object", properties, List.of("title", "description", "priority"), null, null, null);
        return Tool.builder()
                .name(TOOL_NAME)
                .description("创建企业内部 IT 服务工单。该工具会写入数据，执行前必须经过治理审批。")
                .inputSchema(schema)
                .build();
    }

    @Override
    public CallToolResult execute(Map<String, Object> parameters) {
        String requestId = required(parameters, "requestId");
        ItServiceTicketDO existing = findByRequestId(requestId);
        if (existing != null) {
            return success(existing, true);
        }
        ItServiceTicketDO ticket = ItServiceTicketDO.builder()
                .requestId(requestId)
                .title(required(parameters, "title"))
                .description(required(parameters, "description"))
                .priority(required(parameters, "priority"))
                .status("OPEN")
                .createdBy(UserContext.getUsername())
                .build();
        ticketMapper.insert(ticket);
        return success(ticket, false);
    }

    private ItServiceTicketDO findByRequestId(String requestId) {
        return ticketMapper.selectOne(Wrappers.lambdaQuery(ItServiceTicketDO.class)
                .eq(ItServiceTicketDO::getRequestId, requestId)
                .last("limit 1"));
    }

    private String required(Map<String, Object> parameters, String name) {
        Object value = parameters == null ? null : parameters.get(name);
        if (value == null || value.toString().isBlank()) {
            throw new IllegalArgumentException(name + " 不能为空");
        }
        return value.toString().trim();
    }

    private CallToolResult success(ItServiceTicketDO ticket, boolean duplicate) {
        String message = String.format(
                "IT 工单%s：ticketId=%s, requestId=%s, status=%s, priority=%s",
                duplicate ? "已存在（幂等返回）" : "创建成功",
                ticket.getId(), ticket.getRequestId(), ticket.getStatus(), ticket.getPriority());
        return CallToolResult.builder()
                .content(List.of(new TextContent(message)))
                .isError(false)
                .build();
    }
}
