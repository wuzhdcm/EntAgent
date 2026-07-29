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

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class McpParameterSanitizer {
    private static final Set<String> SENSITIVE_MARKERS = Set.of(
            "password", "passwd", "secret", "token", "apikey", "api_key", "credential", "authorization");
    private static final int MAX_VALUE_LENGTH = 160;

    private final ObjectMapper objectMapper;

    public String summarize(Map<String, Object> parameters) {
        Map<String, Object> safe = new LinkedHashMap<>();
        if (parameters != null) {
            parameters.forEach((key, value) -> safe.put(key, sanitize(key, value)));
        }
        try {
            return objectMapper.writeValueAsString(safe);
        } catch (JsonProcessingException ex) {
            return "{\"summary\":\"unavailable\"}";
        }
    }

    private Object sanitize(String key, Object value) {
        String normalized = key == null ? "" : key.toLowerCase(Locale.ROOT);
        if (SENSITIVE_MARKERS.stream().anyMatch(normalized::contains)) {
            return "***REDACTED***";
        }
        if (value instanceof Map<?, ?> nested) {
            Map<String, Object> safe = new LinkedHashMap<>();
            nested.forEach((nestedKey, nestedValue) -> safe.put(String.valueOf(nestedKey),
                    sanitize(String.valueOf(nestedKey), nestedValue)));
            return safe;
        }
        String text = String.valueOf(value);
        return text.length() <= MAX_VALUE_LENGTH ? value : text.substring(0, MAX_VALUE_LENGTH) + "...";
    }
}
