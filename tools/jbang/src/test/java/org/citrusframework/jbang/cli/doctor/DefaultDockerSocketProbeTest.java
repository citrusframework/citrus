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

package org.citrusframework.jbang.cli.doctor;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class DefaultDockerSocketProbeTest {

    private final DefaultDockerSocketProbe probe = new DefaultDockerSocketProbe();

    @Test
    public void shouldRejectMissingUnixSocket() {
        Assertions.assertFalse(probe.isReachable("unix:///citrus-doctor/definitely-missing.sock"));
    }

    @Test
    public void shouldRejectUnreachableTcpEndpoint() {
        Assertions.assertFalse(probe.isReachable("tcp://127.0.0.1:1"));
    }

    @Test
    public void shouldRejectBlankHost() {
        Assertions.assertFalse(probe.isReachable(" "));
    }

    @Test
    public void shouldTranslateNpipeHostToWindowsPipePath() {
        Assertions.assertEquals("\\\\.\\pipe\\docker_engine",
                DefaultDockerSocketProbe.npipePath("npipe:////./pipe/docker_engine"));
        Assertions.assertEquals("\\\\.\\pipe\\docker_engine",
                DefaultDockerSocketProbe.npipePath("npipe://./pipe/docker_engine"));
    }
}
