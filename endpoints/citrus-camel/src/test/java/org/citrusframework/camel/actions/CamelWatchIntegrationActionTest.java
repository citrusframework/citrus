/*
 * Copyright the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.citrusframework.camel.actions;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.citrusframework.camel.UnitTestSupport;
import org.citrusframework.jbang.ProcessAndOutput;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.util.ReflectionTestUtils.getField;

public class CamelWatchIntegrationActionTest extends UnitTestSupport {

    @Test
    public void shouldWatchAndUnwatchCanonicalNameForLegacyIntegrationName() {
        CamelIntegrationExitWatcher watcher = new CamelIntegrationExitWatcher();
        Process process = mock(Process.class);
        ProcessHandle handle = mock(ProcessHandle.class);
        when(process.toHandle()).thenReturn(handle);
        when(handle.onExit()).thenReturn(new CompletableFuture<>());
        ProcessAndOutput pao = mock(ProcessAndOutput.class);
        when(pao.getProcess()).thenReturn(process);

        context.setVariable(CamelIntegrationExitWatcher.CONTEXT_VARIABLE, watcher);
        context.setVariable("kafka-orders:pid", 12345L);
        context.setVariable("kafka-orders:process:12345", pao);

        new CamelWatchIntegrationAction.Builder()
                .integration("kafka-orders.camel")
                .autoRemove(false)
                .withReferenceResolver(context.getReferenceResolver())
                .build()
                .execute(context);

        Map<?, ?> watched = (Map<?, ?>) getField(watcher, "watched");
        assertTrue(watched.containsKey("kafka-orders"), "Watcher should use canonical integration name");

        new CamelUnwatchIntegrationAction.Builder()
                .integration("kafka-orders.camel")
                .withReferenceResolver(context.getReferenceResolver())
                .build()
                .execute(context);

        assertTrue(watched.isEmpty(), "Watcher for canonical integration name should be removed");
    }
}
