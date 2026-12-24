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

package org.citrusframework.mvn.plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugin.logging.Log;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class LintMojoTest {
    @Test
    void mapsOutcomesAndHonorsBothSkipFlags(@TempDir Path base) throws IOException {
        var mojo = new LintMojo();
        var log = mock(Log.class);
        mojo.setLog(log);
        mojo.basedir = base.toFile();
        mojo.sources = List.of("missing.yaml");
        mojo.pluginSkip = true;
        assertDoesNotThrow(mojo::execute);
        mojo.pluginSkip = false;
        mojo.lintSkip = true;
        assertDoesNotThrow(mojo::execute);
        verifyNoInteractions(log);
        mojo.lintSkip = false;
        assertThrows(MojoExecutionException.class, mojo::execute);
        verify(log).error(contains("[lint-input]"));

        Path resources = Files.createDirectories(base.resolve("src/test/resources"));
        Files.writeString(resources.resolve("OrderTest.citrus.yaml"), """
                name: OrderTest
                actions:
                  - echo:
                      message: "${id}"
                """);
        mojo.sources = List.of();
        assertThrows(MojoFailureException.class, mojo::execute);
        verify(log).error(contains("[variable-undefined]"));
        verify(log).info(contains("1 errors, 0 warnings"));
        mojo.failOnError = false;
        assertDoesNotThrow(mojo::execute);

        Files.writeString(resources.resolve("PaymentTest.xml"),
                "<test name='payment'><actions><receive endpoint='payment'/></actions></test>");
        mojo.externalVariables = List.of("id");
        mojo.failOnError = true;
        assertThrows(MojoFailureException.class, mojo::execute);
        verify(log).error(contains("[endpoint-unresolved]"));
        mojo.externalEndpoints = List.of("payment");
        Files.writeString(resources.resolve("DuplicateTest.yaml"), """
                name: DuplicateTest
                variables:
                  - {name: duplicate, value: one}
                  - {name: duplicate, value: two}
                actions: []
                """);
        assertDoesNotThrow(mojo::execute);
        verify(log).warn(contains("[variable-duplicate]"));
        mojo.failOnWarning = true;
        assertThrows(MojoFailureException.class, mojo::execute);

        Files.writeString(base.resolve("caller.yaml"), """
                name: caller
                actions:
                  - apply-template: {file: 'classpath:item.yml'}
                """);
        Files.writeString(Files.createDirectory(base.resolve("templates")).resolve("item.yml"),
                "name: item\nactions: []");
        mojo.sources = List.of("caller.yaml");
        assertThrows(MojoFailureException.class, mojo::execute);
        mojo.resourceRoots = List.of("templates");
        assertDoesNotThrow(mojo::execute);
        verify(log).info(contains("Analyzing 2 YAML and 0 XML"));
    }
}
