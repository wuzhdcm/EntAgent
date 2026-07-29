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

import com.nageoffer.ai.ragent.rag.core.mcp.McpToolExecutor;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class PendingMcpCallStore {
    private final Map<String, PendingCall> calls = new ConcurrentHashMap<>();
    private final Map<String, Object> locks = new ConcurrentHashMap<>();

    public void put(String requestId, McpToolExecutor executor, Map<String, Object> parameters) {
        calls.put(requestId, new PendingCall(executor, Map.copyOf(parameters)));
    }

    public PendingCall get(String requestId) {
        return calls.get(requestId);
    }

    public void remove(String requestId) {
        calls.remove(requestId);
    }

    public Object lock(String requestId) {
        return locks.computeIfAbsent(requestId, ignored -> new Object());
    }

    public record PendingCall(McpToolExecutor executor, Map<String, Object> parameters) {
    }
}
