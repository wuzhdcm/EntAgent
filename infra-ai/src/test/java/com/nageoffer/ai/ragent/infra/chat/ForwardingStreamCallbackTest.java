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

package com.nageoffer.ai.ragent.infra.chat;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;

class ForwardingStreamCallbackTest {

    @Test
    void forwardsToolStatusToDelegate() {
        StreamCallback delegate = mock(StreamCallback.class);
        ForwardingStreamCallback callback = new ForwardingStreamCallback(delegate) {
            @Override
            protected void onFinish(boolean success, Throwable error) {
            }
        };
        ToolCallStatusEvent event = new ToolCallStatusEvent(
                "request-1", "create_it_ticket", "APPROVAL", "PENDING_APPROVAL", "等待确认");

        callback.onToolStatus(event);

        verify(delegate).onToolStatus(event);
    }

    @Test
    void recordsFirstContentOnlyForTheFirstNonBlankChunk() {
        StreamCallback delegate = mock(StreamCallback.class);
        int[] firstContentCount = {0};
        ForwardingStreamCallback callback = new ForwardingStreamCallback(delegate) {
            @Override
            protected void onFirstContent() {
                firstContentCount[0]++;
            }

            @Override
            protected void onFinish(boolean success, Throwable error) {
            }
        };

        callback.onContent("");
        callback.onContent("   ");
        callback.onContent("首个有效内容");
        callback.onContent("后续内容");

        assertThat(firstContentCount[0]).isEqualTo(1);
        verify(delegate, times(4)).onContent(org.mockito.ArgumentMatchers.anyString());
    }
}
