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

package com.nageoffer.ai.ragent.rag.mcp.governance.controller;

import java.util.Date;
import java.util.List;

public final class McpGovernanceModels {
    private McpGovernanceModels() {
    }

    public record ToolCall(String requestId, String traceId, String userId, String username,
                           String userRole, String conversationId, String toolName,
                           String parameterSummary, String riskLevel, String policyDecision,
                           String approvalStatus, Long durationMs, String resultSummary,
                           String failureReason, Date expiresAt, Date createTime) {
    }

    public record ApprovalAction(String requestId, String approvalStatus, boolean executed,
                                 String resultSummary, String message) {
    }

    public record DemoInvokeRequest(String question, String role, String title,
                                    String description, String priority) {
    }

    public record DemoInvocation(String traceId, String requestId, String intent,
                                 String status, List<String> missingParameters, String message) {
    }
}
