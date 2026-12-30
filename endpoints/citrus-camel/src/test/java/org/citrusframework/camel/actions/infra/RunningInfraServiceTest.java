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

package org.citrusframework.camel.actions.infra;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class RunningInfraServiceTest {

    @TempDir
    private Path camelDir;

    @Test
    public void shouldResolveCamelDirFromUserHome() {
        Assertions.assertEquals("/home/user", RunningInfraService.resolveHomeDir("/home/user", "/fallback"));
    }

    @Test
    public void shouldResolveCamelDirWithFallbackToHomeEnvironment() {
        Assertions.assertEquals("/fallback", RunningInfraService.resolveHomeDir(null, "/fallback"));
        Assertions.assertEquals("/fallback", RunningInfraService.resolveHomeDir("", "/fallback"));
        Assertions.assertEquals("/fallback", RunningInfraService.resolveHomeDir("  ", "/fallback"));
        Assertions.assertEquals("/fallback", RunningInfraService.resolveHomeDir("?unknown", "/fallback"));
        Assertions.assertEquals("", RunningInfraService.resolveHomeDir(null, null));
    }

    @Test
    public void shouldFindRunningServiceWithLowestPid() throws IOException {
        long currentPid = ProcessHandle.current().pid();
        Optional<ProcessHandle> parent = ProcessHandle.current().parent()
                .filter(ProcessHandle::isAlive)
                .filter(handle -> handle.pid() != currentPid);
        Assumptions.assumeTrue(parent.isPresent());
        long parentPid = parent.get().pid();

        Files.writeString(camelDir.resolve("infra-my-service-%d.json".formatted(currentPid)), "{\"host\":\"current\"}");
        Files.writeString(camelDir.resolve("infra-my-service-%d.json".formatted(parentPid)), "{\"host\":\"parent\"}");

        Optional<RunningInfraService> runningService = RunningInfraService.find(camelDir, "my-service");

        Assertions.assertTrue(runningService.isPresent());
        Assertions.assertEquals(Math.min(currentPid, parentPid), runningService.get().pid());
        Assertions.assertEquals(currentPid < parentPid ? "current" : "parent", runningService.get().properties().get("host"));
    }
}
