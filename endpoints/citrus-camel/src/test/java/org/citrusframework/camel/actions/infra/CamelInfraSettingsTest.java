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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;

@Isolated("Mutates global citrus.camel.infra System properties")
public class CamelInfraSettingsTest extends org.citrusframework.junit.jupiter.AbstractUnitTest {

    @TempDir
    private Path workingDir;

    @AfterEach
    public void cleanup() {
        System.clearProperty("citrus.camel.infra.reuse");
        System.clearProperty("citrus.camel.infra.working.dir");
    }

    @Test
    public void shouldNotReuseByDefault() {
        Assertions.assertFalse(CamelInfraSettings.isReuse());
    }

    @Test
    public void shouldReadReuseFromSystemProperty() {
        System.setProperty("citrus.camel.infra.reuse", "true");
        Assertions.assertTrue(CamelInfraSettings.isReuse());

        System.setProperty("citrus.camel.infra.reuse", "false");
        Assertions.assertFalse(CamelInfraSettings.isReuse());
    }

    @Test
    public void shouldUseCamelDirInUserHomeByDefault() {
        Assertions.assertEquals(Path.of(System.getProperty("user.home"), ".camel"), CamelInfraSettings.getWorkingDir());

        System.setProperty("citrus.camel.infra.working.dir", " ");
        Assertions.assertEquals(Path.of(System.getProperty("user.home"), ".camel"), CamelInfraSettings.getWorkingDir());
    }

    @Test
    public void shouldReadWorkingDirFromSystemProperty() {
        System.setProperty("citrus.camel.infra.working.dir", workingDir.toString());
        Assertions.assertEquals(workingDir, CamelInfraSettings.getWorkingDir());
    }

    @Test
    public void shouldReuseServiceFromConfiguredWorkingDir() throws IOException {
        System.setProperty("citrus.camel.infra.working.dir", workingDir.toString());
        Files.writeString(workingDir.resolve("infra-nats-%d.json".formatted(ProcessHandle.current().pid())),
                "{\"servers\":\"running-host:4222\"}");

        new CamelRunInfraAction.Builder().service("nats").reuse(true).build().execute(context);

        Assertions.assertEquals("running-host:4222", context.getVariable("CITRUS_CAMEL_INFRA_NATS_SERVERS"));
    }
}
