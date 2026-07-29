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

package com.nageoffer.ai.ragent.rag.mcp.governance.demo;

import cn.hutool.core.util.IdUtil;
import com.nageoffer.ai.ragent.framework.context.UserContext;
import com.nageoffer.ai.ragent.framework.exception.ClientException;
import com.nageoffer.ai.ragent.framework.trace.RagTraceContext;
import com.nageoffer.ai.ragent.rag.dao.entity.RagTraceRunDO;
import com.nageoffer.ai.ragent.rag.mcp.governance.McpGovernanceContext;
import com.nageoffer.ai.ragent.rag.mcp.governance.McpGovernanceService;
import com.nageoffer.ai.ragent.rag.mcp.governance.controller.McpGovernanceModels.DemoInvocation;
import com.nageoffer.ai.ragent.rag.mcp.governance.controller.McpGovernanceModels.DemoInvokeRequest;
import com.nageoffer.ai.ragent.rag.mcp.governance.controller.McpGovernanceModels.ToolCall;
import com.nageoffer.ai.ragent.rag.mcp.governance.demo.McpGovernanceDemoTraceSteps.ParameterExtraction;
import com.nageoffer.ai.ragent.rag.mcp.ticket.CreateItTicketMcpExecutor;
import com.nageoffer.ai.ragent.rag.service.RagTraceRecordService;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.List;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "rag.mcp.governance", name = "demo-enabled", havingValue = "true")
public class McpGovernanceDemoService {
    private final McpGovernanceDemoTraceSteps traceSteps;
    private final McpGovernanceService governanceService;
    private final CreateItTicketMcpExecutor ticketExecutor;
    private final RagTraceRecordService traceRecordService;

    public DemoInvocation invoke(DemoInvokeRequest request) {
        validate(request);
        String traceId = IdUtil.getSnowflakeNextIdStr();
        String taskId = IdUtil.getSnowflakeNextIdStr();
        Date startedAt = new Date();
        long startMillis = System.currentTimeMillis();
        traceRecordService.startRun(RagTraceRunDO.builder()
                .traceId(traceId)
                .traceName("mcp-governance-local-demo")
                .entryMethod("McpGovernanceDemoService.invoke")
                .taskId(taskId)
                .userId(UserContext.getUserId())
                .status("RUNNING")
                .startTime(startedAt)
                .build());

        String previousTraceId = RagTraceContext.getTraceId();
        String previousTaskId = RagTraceContext.getTaskId();
        McpGovernanceContext.InvocationContext previousGovernance = McpGovernanceContext.get();
        String runStatus = "SUCCESS";
        String error = null;
        try {
            RagTraceContext.setTraceId(traceId);
            RagTraceContext.setTaskId(taskId);
            String intent = traceSteps.identifyIntent(request.question());
            ParameterExtraction extraction = traceSteps.extractParameters(request);
            if (extraction.needsClarification()) {
                String message = "创建 IT 工单还需要参数：" + String.join("、", extraction.missingRequired());
                return new DemoInvocation(traceId, null, intent, "NEED_CLARIFICATION",
                        extraction.missingRequired(), message);
            }

            McpGovernanceContext.set(new McpGovernanceContext.InvocationContext(
                    UserContext.getUserId(), UserContext.getUsername(), request.role(),
                    null, taskId, null));
            CallToolResult result = governanceService.govern(ticketExecutor, extraction.parameters());
            ToolCall call = governanceService.latestCallByTraceId(traceId);
            String status = call == null ? "NO_AUDIT_RECORD" : call.approvalStatus();
            return new DemoInvocation(traceId, call == null ? null : call.requestId(), intent, status,
                    List.of(), String.valueOf(result.content()));
        } catch (RuntimeException ex) {
            runStatus = "ERROR";
            error = ex.getMessage();
            throw ex;
        } finally {
            traceRecordService.finishRun(traceId, runStatus, error, new Date(),
                    System.currentTimeMillis() - startMillis);
            restoreTrace(previousTraceId, previousTaskId);
            if (previousGovernance == null) {
                McpGovernanceContext.clear();
            } else {
                McpGovernanceContext.set(previousGovernance);
            }
        }
    }

    private void validate(DemoInvokeRequest request) {
        if (request == null || request.question() == null || request.question().isBlank()) {
            throw new ClientException("question 不能为空");
        }
        if (request.role() == null || !List.of("user", "admin").contains(request.role().toLowerCase())) {
            throw new ClientException("演示 role 仅支持 user 或 admin");
        }
    }

    private void restoreTrace(String traceId, String taskId) {
        RagTraceContext.clear();
        if (traceId != null) {
            RagTraceContext.setTraceId(traceId);
        }
        if (taskId != null) {
            RagTraceContext.setTaskId(taskId);
        }
    }
}
