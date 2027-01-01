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

package org.citrusframework.camel.yaml;

import org.citrusframework.camel.cli.CamelCli;
import org.citrusframework.jbang.ProcessAndOutput;
import org.citrusframework.yaml.YamlTestLoader;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies the arguments passed to the Camel CLI send command without running the Camel CLI.
 */
public class CliCmdSendOptionsTest extends AbstractYamlActionTest {

    @Test
    public void shouldPassSendOptions() {
        CamelCli camelCli = Mockito.mock(CamelCli.class);
        when(camelCli.send(any(String[].class))).thenReturn(Mockito.mock(ProcessAndOutput.class));
        context.getReferenceResolver().bind("camelCli", camelCli);

        YamlTestLoader testLoader = createTestLoader("classpath:org/citrusframework/camel/yaml/camel-cli-cmd-send-options.citrus.it.yaml");
        testLoader.load();

        verify(camelCli).send(
                "--timeout", "20000",
                "--header", "foo=bar",
                "--body", "Hello Camel",
                "--infra", "kafka",
                "--endpoint", "kafka:orders");
    }
}
