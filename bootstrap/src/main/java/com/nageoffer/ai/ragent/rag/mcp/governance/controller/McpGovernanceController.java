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

import cn.dev33.satoken.stp.StpUtil;
import com.nageoffer.ai.ragent.framework.convention.Result;
import com.nageoffer.ai.ragent.framework.web.Results;
import com.nageoffer.ai.ragent.rag.mcp.governance.McpGovernanceService;
import com.nageoffer.ai.ragent.rag.mcp.governance.controller.McpGovernanceModels.ApprovalAction;
import com.nageoffer.ai.ragent.rag.mcp.governance.controller.McpGovernanceModels.ToolCall;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/admin/mcp-governance")
public class McpGovernanceController {
    private final McpGovernanceService governanceService;

    @GetMapping("/calls")
    public Result<List<ToolCall>> calls() {
        StpUtil.checkRole("admin");
        return Results.success(governanceService.listCalls());
    }

    @PostMapping("/calls/{requestId}/approve")
    public Result<ApprovalAction> approve(@PathVariable String requestId) {
        StpUtil.checkRole("admin");
        return Results.success(governanceService.approve(requestId));
    }

    @PostMapping("/calls/{requestId}/reject")
    public Result<ApprovalAction> reject(@PathVariable String requestId) {
        StpUtil.checkRole("admin");
        return Results.success(governanceService.reject(requestId));
    }
}
