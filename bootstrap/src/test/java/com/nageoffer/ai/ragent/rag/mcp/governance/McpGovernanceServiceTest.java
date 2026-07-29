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

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nageoffer.ai.ragent.rag.core.mcp.McpToolExecutor;
import com.nageoffer.ai.ragent.rag.mcp.governance.controller.McpGovernanceModels.ApprovalAction;
import com.nageoffer.ai.ragent.rag.mcp.governance.dao.entity.McpToolCallDO;
import com.nageoffer.ai.ragent.rag.mcp.governance.dao.mapper.McpToolCallMapper;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.JsonSchema;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class McpGovernanceServiceTest {
    @AfterEach
    void clearContext() {
        McpGovernanceContext.clear();
    }

    @Test
    void rejectsLowRiskWriteForUser() {
        TestFixture fixture = fixture("user");

        CallToolResult result = fixture.service.govern(fixture.executor, toolParameters());

        assertThat(result.isError()).isTrue();
        verify(fixture.executor, times(0)).execute(any());
        ArgumentCaptor<McpToolCallDO> captor = ArgumentCaptor.forClass(McpToolCallDO.class);
        verify(fixture.mapper).insert(captor.capture());
        assertThat(captor.getValue().getApprovalStatus()).isEqualTo("REJECTED");
    }

    @Test
    void approvesOnceAndDoesNotExecuteOnDuplicateConfirmation() {
        TestFixture fixture = fixture("admin");
        AtomicReference<McpToolCallDO> stored = new AtomicReference<>();
        when(fixture.mapper.insert(any(McpToolCallDO.class))).thenAnswer(invocation -> {
            stored.set(invocation.getArgument(0));
            return 1;
        });
        when(fixture.mapper.selectOne(any())).thenAnswer(ignored -> stored.get());
        when(fixture.mapper.updateById(any(McpToolCallDO.class))).thenAnswer(invocation -> {
            stored.set(invocation.getArgument(0));
            return 1;
        });

        CallToolResult pending = fixture.service.govern(fixture.executor, toolParameters());
        String requestId = stored.get().getRequestId();
        ApprovalAction first = fixture.service.approve(requestId);
        ApprovalAction duplicate = fixture.service.approve(requestId);

        assertThat(pending.content().toString()).contains("等待人工确认", requestId);
        assertThat(first.approvalStatus()).isEqualTo("EXECUTED");
        assertThat(duplicate.message()).contains("未重复调用工具");
        verify(fixture.executor, times(1)).execute(any());
    }

    @Test
    void expiresApprovalWithoutExecutingAndRecordsTraceStatus() {
        TestFixture fixture = fixture("admin");
        fixture.properties.setApprovalTtl(Duration.ofMillis(-1));
        AtomicReference<McpToolCallDO> stored = persistentCall(fixture);

        fixture.service.govern(fixture.executor, toolParameters());
        ApprovalAction action = fixture.service.approve(stored.get().getRequestId());

        assertThat(action.approvalStatus()).isEqualTo("EXPIRED");
        verify(fixture.executor, never()).execute(any());
        verify(fixture.traceSteps).approval("EXPIRED");
    }

    @Test
    void marksApprovalFailedAfterPendingParametersAreLost() {
        TestFixture fixture = fixture("admin");
        AtomicReference<McpToolCallDO> stored = persistentCall(fixture);

        fixture.service.govern(fixture.executor, toolParameters());
        String requestId = stored.get().getRequestId();
        fixture.pendingStore.remove(requestId);
        ApprovalAction action = fixture.service.approve(requestId);

        assertThat(action.approvalStatus()).isEqualTo("FAILED");
        assertThat(action.message()).contains("重新发起");
        verify(fixture.executor, never()).execute(any());
        verify(fixture.traceSteps).approval("FAILED");
    }

    @Test
    void rejectReloadsStateInsideLockAndCannotOverwriteExecutedCall() {
        TestFixture fixture = fixture("admin");
        McpToolCallDO pending = McpToolCallDO.builder()
                .requestId("request-1")
                .approvalStatus("PENDING_APPROVAL")
                .build();
        McpToolCallDO executed = McpToolCallDO.builder()
                .requestId("request-1")
                .approvalStatus("EXECUTED")
                .build();
        when(fixture.mapper.selectOne(any())).thenReturn(pending, executed);

        assertThatThrownBy(() -> fixture.service.reject("request-1"))
                .hasMessageContaining("已执行的调用不能拒绝");
        verify(fixture.mapper, never()).updateById(any(McpToolCallDO.class));
    }

    private TestFixture fixture(String role) {
        McpGovernanceProperties properties = new McpGovernanceProperties();
        properties.getToolRisks().put("create_it_ticket", McpRiskLevel.WRITE_LOW_RISK);
        properties.getToolAllowedRoles().put("create_it_ticket", List.of("admin"));
        McpToolCallMapper mapper = mock(McpToolCallMapper.class);
        McpToolExecutor executor = mock(McpToolExecutor.class);
        when(executor.getToolId()).thenReturn("create_it_ticket");
        when(executor.getToolDefinition()).thenReturn(tool());
        when(executor.execute(any())).thenReturn(CallToolResult.builder()
                .content(List.of(new TextContent("created ticket-001"))).isError(false).build());
        PendingMcpCallStore pendingStore = new PendingMcpCallStore();
        McpGovernanceTraceSteps traceSteps = spy(new McpGovernanceTraceSteps());
        McpGovernanceService service = new McpGovernanceService(
                properties, new McpToolPolicyEngine(properties), traceSteps,
                new McpParameterSanitizer(new ObjectMapper()), mapper, pendingStore);
        McpGovernanceContext.set(new McpGovernanceContext.InvocationContext(
                "user-1", "tester", role, "conversation-1", "task-1", null));
        return new TestFixture(service, mapper, executor, properties, pendingStore, traceSteps);
    }

    private AtomicReference<McpToolCallDO> persistentCall(TestFixture fixture) {
        AtomicReference<McpToolCallDO> stored = new AtomicReference<>();
        when(fixture.mapper.insert(any(McpToolCallDO.class))).thenAnswer(invocation -> {
            stored.set(invocation.getArgument(0));
            return 1;
        });
        when(fixture.mapper.selectOne(any())).thenAnswer(ignored -> stored.get());
        when(fixture.mapper.updateById(any(McpToolCallDO.class))).thenAnswer(invocation -> {
            stored.set(invocation.getArgument(0));
            return 1;
        });
        return stored;
    }

    private Tool tool() {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("title", Map.of("type", "string"));
        return Tool.builder().name("create_it_ticket").description("create")
                .inputSchema(new JsonSchema("object", fields, List.of("title"), null, null, null)).build();
    }

    private Map<String, Object> toolParameters() {
        return Map.of("title", "VPN 无法连接", "description", "远程办公故障", "priority", "HIGH");
    }

    private record TestFixture(McpGovernanceService service, McpToolCallMapper mapper,
                               McpToolExecutor executor, McpGovernanceProperties properties,
                               PendingMcpCallStore pendingStore, McpGovernanceTraceSteps traceSteps) {
    }
}
