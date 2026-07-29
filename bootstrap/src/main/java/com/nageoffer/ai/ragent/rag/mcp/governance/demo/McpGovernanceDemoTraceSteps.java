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

import com.nageoffer.ai.ragent.framework.trace.RagTraceNode;
import com.nageoffer.ai.ragent.rag.mcp.governance.controller.McpGovernanceModels.DemoInvokeRequest;
import com.nageoffer.ai.ragent.rag.mcp.ticket.CreateItTicketMcpExecutor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class McpGovernanceDemoTraceSteps {
    @RagTraceNode(name = "intent-resolve", type = "INTENT")
    public String identifyIntent(String question) {
        return CreateItTicketMcpExecutor.TOOL_NAME;
    }

    @RagTraceNode(name = "mcp-parameter-extraction", type = "MCP_PARAMETER")
    public ParameterExtraction extractParameters(DemoInvokeRequest request) {
        Map<String, Object> parameters = new LinkedHashMap<>();
        List<String> missing = new ArrayList<>();
        putOrMissing(parameters, missing, "title", request.title());
        putOrMissing(parameters, missing, "description", request.description());
        putOrMissing(parameters, missing, "priority", request.priority());
        return new ParameterExtraction(parameters, missing);
    }

    private void putOrMissing(Map<String, Object> parameters, List<String> missing,
                              String name, String value) {
        if (value == null || value.isBlank()) {
            missing.add(name);
        } else {
            parameters.put(name, value.trim());
        }
    }

    public record ParameterExtraction(Map<String, Object> parameters, List<String> missingRequired) {
        public boolean needsClarification() {
            return !missingRequired.isEmpty();
        }
    }
}
