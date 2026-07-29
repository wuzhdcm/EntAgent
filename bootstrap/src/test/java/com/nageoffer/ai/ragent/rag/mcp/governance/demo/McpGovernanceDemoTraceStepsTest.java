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

import com.nageoffer.ai.ragent.rag.mcp.governance.controller.McpGovernanceModels.DemoInvokeRequest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class McpGovernanceDemoTraceStepsTest {
    private final McpGovernanceDemoTraceSteps steps = new McpGovernanceDemoTraceSteps();

    @Test
    void returnsMissingSchemaFieldsForClarification() {
        DemoInvokeRequest request = new DemoInvokeRequest(
                "帮我创建 IT 工单", "admin", "VPN 无法连接", null, null);

        McpGovernanceDemoTraceSteps.ParameterExtraction result = steps.extractParameters(request);

        assertThat(result.needsClarification()).isTrue();
        assertThat(result.missingRequired()).containsExactly("description", "priority");
        assertThat(result.parameters()).containsEntry("title", "VPN 无法连接");
    }

    @Test
    void extractsCompleteTicketParameters() {
        DemoInvokeRequest request = new DemoInvokeRequest(
                "帮我创建 IT 工单", "admin", "VPN 无法连接", "远程办公受影响", "HIGH");

        McpGovernanceDemoTraceSteps.ParameterExtraction result = steps.extractParameters(request);

        assertThat(result.needsClarification()).isFalse();
        assertThat(result.parameters()).containsEntry("priority", "HIGH");
    }
}
