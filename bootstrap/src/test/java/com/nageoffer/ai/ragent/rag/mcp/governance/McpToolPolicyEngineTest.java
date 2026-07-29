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

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class McpToolPolicyEngineTest {
    private final McpGovernanceProperties properties = properties();
    private final McpToolPolicyEngine engine = new McpToolPolicyEngine(properties);

    @Test
    void allowsReadOnlyForAuthenticatedUser() {
        assertThat(engine.decide("user", "ticket_query", McpRiskLevel.READ_ONLY))
                .isEqualTo(McpPolicyDecision.ALLOW);
    }

    @Test
    void requiresApprovalForAdminLowRiskWrite() {
        assertThat(engine.decide("admin", "create_it_ticket", McpRiskLevel.WRITE_LOW_RISK))
                .isEqualTo(McpPolicyDecision.REQUIRE_APPROVAL);
    }

    @Test
    void deniesWriteForUserAndHighRiskForAdmin() {
        assertThat(engine.decide("user", "create_it_ticket", McpRiskLevel.WRITE_LOW_RISK))
                .isEqualTo(McpPolicyDecision.DENY);
        assertThat(engine.decide("admin", "delete_all", McpRiskLevel.WRITE_HIGH_RISK))
                .isEqualTo(McpPolicyDecision.DENY);
    }

    @Test
    void deniesToolNotExplicitlyAllowedEvenWhenRoleAndRiskWouldOtherwisePass() {
        assertThat(engine.decide("user", "unlisted_query", McpRiskLevel.READ_ONLY))
                .isEqualTo(McpPolicyDecision.DENY);
        assertThat(engine.decide("admin", "other_writer", McpRiskLevel.WRITE_LOW_RISK))
                .isEqualTo(McpPolicyDecision.DENY);
    }

    private McpGovernanceProperties properties() {
        McpGovernanceProperties configured = new McpGovernanceProperties();
        configured.setToolAllowedRoles(Map.of(
                "ticket_query", List.of("user", "admin"),
                "create_it_ticket", List.of("admin"),
                "delete_all", List.of("admin")));
        return configured;
    }
}
