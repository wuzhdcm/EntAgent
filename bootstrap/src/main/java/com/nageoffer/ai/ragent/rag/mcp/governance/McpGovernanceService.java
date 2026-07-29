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

import cn.hutool.core.util.IdUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.nageoffer.ai.ragent.framework.context.UserContext;
import com.nageoffer.ai.ragent.framework.exception.ClientException;
import com.nageoffer.ai.ragent.framework.trace.RagTraceContext;
import com.nageoffer.ai.ragent.infra.chat.ToolCallStatusEvent;
import com.nageoffer.ai.ragent.rag.core.mcp.McpToolExecutor;
import com.nageoffer.ai.ragent.rag.mcp.governance.PendingMcpCallStore.PendingCall;
import com.nageoffer.ai.ragent.rag.mcp.governance.controller.McpGovernanceModels.ApprovalAction;
import com.nageoffer.ai.ragent.rag.mcp.governance.controller.McpGovernanceModels.ToolCall;
import com.nageoffer.ai.ragent.rag.mcp.governance.dao.entity.McpToolCallDO;
import com.nageoffer.ai.ragent.rag.mcp.governance.dao.mapper.McpToolCallMapper;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class McpGovernanceService {
    private static final int SUMMARY_LIMIT = 1000;

    private final McpGovernanceProperties properties;
    private final McpToolPolicyEngine policyEngine;
    private final McpGovernanceTraceSteps traceSteps;
    private final McpParameterSanitizer sanitizer;
    private final McpToolCallMapper callMapper;
    private final PendingMcpCallStore pendingStore;

    public CallToolResult govern(McpToolExecutor executor, Map<String, Object> parameters) {
        Map<String, Object> safeParameters = parameters == null ? Map.of() : new HashMap<>(parameters);
        if (!properties.isEnabled()) {
            return traceSteps.execute(executor, safeParameters);
        }

        String toolName = executor.getToolId();
        McpGovernanceContext.InvocationContext context = currentContext();
        McpRiskLevel risk = traceSteps.assessRisk(toolName, properties);
        notify(context, null, toolName, "RISK", risk.name(), "工具风险已识别");
        McpPolicyDecision decision = traceSteps.checkPolicy(context.role(), toolName, risk, policyEngine);
        notify(context, null, toolName, "POLICY", decision.name(), "工具策略校验完成");

        String requestId = IdUtil.fastSimpleUUID();
        McpToolCallDO call = baseCall(requestId, context, toolName, safeParameters, risk, decision);
        if (decision == McpPolicyDecision.DENY) {
            call.setApprovalStatus(McpApprovalStatus.REJECTED.name());
            call.setFailureReason("当前角色无权执行该风险等级工具");
            callMapper.insert(call);
            traceSteps.approval(McpApprovalStatus.REJECTED.name());
            notify(context, requestId, toolName, "APPROVAL", "REJECTED", call.getFailureReason());
            return messageResult("工具调用已拒绝，requestId=" + requestId + "，原因：" + call.getFailureReason(), true);
        }
        if (decision == McpPolicyDecision.REQUIRE_APPROVAL) {
            Date expiresAt = new Date(System.currentTimeMillis() + properties.getApprovalTtl().toMillis());
            call.setApprovalStatus(McpApprovalStatus.PENDING_APPROVAL.name());
            call.setExpiresAt(expiresAt);
            callMapper.insert(call);
            Map<String, Object> executableParameters = new HashMap<>(safeParameters);
            executableParameters.put("requestId", requestId);
            pendingStore.put(requestId, executor, executableParameters);
            traceSteps.approval(McpApprovalStatus.PENDING_APPROVAL.name());
            notify(context, requestId, toolName, "APPROVAL", "PENDING_APPROVAL", "写操作等待人工确认");
            return messageResult("写操作等待人工确认，requestId=" + requestId + "。审批前不会执行工具。", false);
        }

        call.setApprovalStatus(McpApprovalStatus.APPROVED.name());
        call.setApprovedAt(new Date());
        callMapper.insert(call);
        return executeAndRecord(call, executor, safeParameters, context);
    }

    public List<ToolCall> listCalls() {
        return callMapper.selectList(Wrappers.lambdaQuery(McpToolCallDO.class)
                        .orderByDesc(McpToolCallDO::getCreateTime)
                        .last("limit 100"))
                .stream().map(this::toView).toList();
    }

    public ToolCall latestCallByTraceId(String traceId) {
        McpToolCallDO call = callMapper.selectOne(Wrappers.lambdaQuery(McpToolCallDO.class)
                .eq(McpToolCallDO::getTraceId, traceId)
                .orderByDesc(McpToolCallDO::getCreateTime)
                .last("limit 1"));
        return call == null ? null : toView(call);
    }

    public ApprovalAction approve(String requestId) {
        McpToolCallDO call = requireCall(requestId);
        synchronized (pendingStore.lock(requestId)) {
            call = requireCall(requestId);
            if (McpApprovalStatus.EXECUTED.name().equals(call.getApprovalStatus())) {
                return new ApprovalAction(requestId, call.getApprovalStatus(), true,
                        call.getResultSummary(), "该 requestId 已执行，未重复调用工具");
            }
            if (!McpApprovalStatus.PENDING_APPROVAL.name().equals(call.getApprovalStatus())) {
                throw new ClientException("当前状态不允许审批: " + call.getApprovalStatus());
            }
            if (call.getExpiresAt() != null && call.getExpiresAt().before(new Date())) {
                call.setApprovalStatus(McpApprovalStatus.EXPIRED.name());
                call.setFailureReason("审批已过期");
                callMapper.updateById(call);
                pendingStore.remove(requestId);
                McpToolCallDO expiredCall = call;
                withTrace(expiredCall.getTraceId(),
                        () -> traceSteps.approval(McpApprovalStatus.EXPIRED.name()));
                return new ApprovalAction(requestId, call.getApprovalStatus(), false, null, "审批已过期");
            }
            PendingCall pending = pendingStore.get(requestId);
            if (pending == null) {
                call.setApprovalStatus(McpApprovalStatus.FAILED.name());
                call.setFailureReason("服务重启后原始参数已清理，请重新发起工具调用");
                callMapper.updateById(call);
                McpToolCallDO failedCall = call;
                withTrace(failedCall.getTraceId(),
                        () -> traceSteps.approval(McpApprovalStatus.FAILED.name()));
                return new ApprovalAction(requestId, call.getApprovalStatus(), false, null, call.getFailureReason());
            }
            call.setApprovalStatus(McpApprovalStatus.APPROVED.name());
            call.setApprovedAt(new Date());
            callMapper.updateById(call);

            McpToolCallDO approvedCall = call;
            McpGovernanceContext.InvocationContext context = contextFrom(approvedCall);
            withTrace(approvedCall.getTraceId(), () -> traceSteps.approval(McpApprovalStatus.APPROVED.name()));
            CallToolResult result = withTrace(approvedCall.getTraceId(),
                    () -> executeAndRecord(approvedCall, pending.executor(), pending.parameters(), context));
            McpToolCallDO updated = requireCall(requestId);
            return new ApprovalAction(requestId, updated.getApprovalStatus(),
                    !Boolean.TRUE.equals(result.isError()), updated.getResultSummary(),
                    Boolean.TRUE.equals(result.isError()) ? "工具执行失败" : "审批并执行成功");
        }
    }

    public ApprovalAction reject(String requestId) {
        McpToolCallDO call = requireCall(requestId);
        synchronized (pendingStore.lock(requestId)) {
            call = requireCall(requestId);
            if (McpApprovalStatus.EXECUTED.name().equals(call.getApprovalStatus())) {
                throw new ClientException("已执行的调用不能拒绝");
            }
            if (!McpApprovalStatus.PENDING_APPROVAL.name().equals(call.getApprovalStatus())) {
                throw new ClientException("当前状态不允许拒绝: " + call.getApprovalStatus());
            }
            call.setApprovalStatus(McpApprovalStatus.REJECTED.name());
            call.setFailureReason("审批人拒绝执行");
            callMapper.updateById(call);
            pendingStore.remove(requestId);
            McpToolCallDO rejectedCall = call;
            withTrace(rejectedCall.getTraceId(),
                    () -> traceSteps.approval(McpApprovalStatus.REJECTED.name()));
            return new ApprovalAction(requestId, call.getApprovalStatus(), false, null, call.getFailureReason());
        }
    }

    private CallToolResult executeAndRecord(McpToolCallDO call, McpToolExecutor executor,
                                            Map<String, Object> parameters,
                                            McpGovernanceContext.InvocationContext context) {
        long start = System.currentTimeMillis();
        try {
            notify(context, call.getRequestId(), call.getToolName(), "EXECUTION", "RUNNING", "工具开始执行");
            CallToolResult result = traceSteps.execute(executor, parameters);
            call.setDurationMs(System.currentTimeMillis() - start);
            call.setResultSummary(limit(String.valueOf(result.content())));
            call.setExecutedAt(new Date());
            call.setApprovalStatus(Boolean.TRUE.equals(result.isError())
                    ? McpApprovalStatus.FAILED.name() : McpApprovalStatus.EXECUTED.name());
            if (Boolean.TRUE.equals(result.isError())) {
                call.setFailureReason(call.getResultSummary());
            }
            callMapper.updateById(call);
            pendingStore.remove(call.getRequestId());
            notify(context, call.getRequestId(), call.getToolName(), "EXECUTION", call.getApprovalStatus(),
                    Boolean.TRUE.equals(result.isError()) ? "工具执行失败" : "工具执行完成");
            return result;
        } catch (RuntimeException ex) {
            call.setDurationMs(System.currentTimeMillis() - start);
            call.setApprovalStatus(McpApprovalStatus.FAILED.name());
            call.setFailureReason(limit(ex.getMessage()));
            callMapper.updateById(call);
            pendingStore.remove(call.getRequestId());
            notify(context, call.getRequestId(), call.getToolName(), "EXECUTION", "FAILED", "工具执行异常");
            throw ex;
        }
    }

    private McpToolCallDO baseCall(String requestId, McpGovernanceContext.InvocationContext context,
                                   String toolName, Map<String, Object> parameters,
                                   McpRiskLevel risk, McpPolicyDecision decision) {
        return McpToolCallDO.builder()
                .requestId(requestId)
                .idempotencyKey(requestId)
                .traceId(RagTraceContext.getTraceId())
                .userId(context.userId())
                .username(context.username())
                .userRole(context.role())
                .conversationId(context.conversationId())
                .taskId(context.taskId())
                .toolName(toolName)
                .parameterSummary(sanitizer.summarize(parameters))
                .riskLevel(risk.name())
                .policyDecision(decision.name())
                .durationMs(0L)
                .build();
    }

    private McpGovernanceContext.InvocationContext currentContext() {
        McpGovernanceContext.InvocationContext context = McpGovernanceContext.get();
        return context != null ? context : new McpGovernanceContext.InvocationContext(
                UserContext.getUserId(), UserContext.getUsername(), UserContext.getRole(), null,
                RagTraceContext.getTaskId(), null);
    }

    private McpGovernanceContext.InvocationContext contextFrom(McpToolCallDO call) {
        return new McpGovernanceContext.InvocationContext(call.getUserId(), call.getUsername(), call.getUserRole(),
                call.getConversationId(), call.getTaskId(), null);
    }

    private void notify(McpGovernanceContext.InvocationContext context, String requestId, String toolName,
                        String stage, String status, String message) {
        if (context.callback() != null) {
            context.callback().onToolStatus(new ToolCallStatusEvent(requestId, toolName, stage, status, message));
        }
    }

    private McpToolCallDO requireCall(String requestId) {
        McpToolCallDO call = callMapper.selectOne(Wrappers.lambdaQuery(McpToolCallDO.class)
                .eq(McpToolCallDO::getRequestId, requestId)
                .last("limit 1"));
        if (call == null) {
            throw new ClientException("工具调用 requestId 不存在");
        }
        return call;
    }

    private ToolCall toView(McpToolCallDO call) {
        return new ToolCall(call.getRequestId(), call.getTraceId(), call.getUserId(), call.getUsername(),
                call.getUserRole(), call.getConversationId(), call.getToolName(), call.getParameterSummary(),
                call.getRiskLevel(), call.getPolicyDecision(), call.getApprovalStatus(), call.getDurationMs(),
                call.getResultSummary(), call.getFailureReason(), call.getExpiresAt(), call.getCreateTime());
    }

    private CallToolResult messageResult(String message, boolean error) {
        return CallToolResult.builder().content(List.of(new TextContent(message))).isError(error).build();
    }

    private String limit(String value) {
        if (value == null || value.length() <= SUMMARY_LIMIT) {
            return value;
        }
        return value.substring(0, SUMMARY_LIMIT);
    }

    private void withTrace(String traceId, Runnable action) {
        withTrace(traceId, () -> {
            action.run();
            return null;
        });
    }

    private <T> T withTrace(String traceId, java.util.function.Supplier<T> action) {
        String previous = RagTraceContext.getTraceId();
        try {
            RagTraceContext.setTraceId(traceId);
            return action.get();
        } finally {
            if (previous == null) {
                RagTraceContext.clear();
            } else {
                RagTraceContext.setTraceId(previous);
            }
        }
    }
}
