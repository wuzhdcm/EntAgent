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

package com.nageoffer.ai.ragent.rag.mcp.ticket;

import com.nageoffer.ai.ragent.rag.mcp.ticket.dao.entity.ItServiceTicketDO;
import com.nageoffer.ai.ragent.rag.mcp.ticket.dao.mapper.ItServiceTicketMapper;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CreateItTicketMcpExecutorTest {
    @Test
    void returnsExistingTicketForSameRequestId() {
        ItServiceTicketMapper mapper = mock(ItServiceTicketMapper.class);
        AtomicReference<ItServiceTicketDO> stored = new AtomicReference<>();
        when(mapper.selectOne(any())).thenAnswer(ignored -> stored.get());
        when(mapper.insert(any(ItServiceTicketDO.class))).thenAnswer(invocation -> {
            ItServiceTicketDO value = invocation.getArgument(0);
            value.setId("ticket-001");
            stored.set(value);
            return 1;
        });
        CreateItTicketMcpExecutor executor = new CreateItTicketMcpExecutor(mapper);
        Map<String, Object> parameters = Map.of(
                "requestId", "request-001", "title", "VPN 无法连接",
                "description", "远程办公网络无法建立 VPN", "priority", "HIGH");

        String first = executor.execute(parameters).content().toString();
        String second = executor.execute(parameters).content().toString();

        assertThat(first).contains("创建成功", "ticket-001");
        assertThat(second).contains("幂等返回", "ticket-001");
        verify(mapper, times(1)).insert(any(ItServiceTicketDO.class));
    }
}
