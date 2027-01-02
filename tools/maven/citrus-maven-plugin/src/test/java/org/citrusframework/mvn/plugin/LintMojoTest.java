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
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugin.logging.Log;
import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.rules.Rule;
import org.citrusframework.lint.spi.LintRule;
import org.citrusframework.lint.spi.LintRuleContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class LintMojoTest {
    @Test
    void limitsHarnessBindingsToTheirDeclaredSource(@TempDir Path base) throws IOException {
        var mojo = new LintMojo();
        mojo.basedir = base.toFile();
        Path dir = Files.createDirectories(base.resolve("src/test/resources"));
        String yaml = """
                name: test
                actions:
                  - applyTemplate:
                      name: print
                      parameters:
                        - {name: text, value: "${greeting}"}
                """;
        Path first = Files.writeString(dir.resolve("One.citrus.yaml"), yaml);
        assertThrows(MojoFailureException.class, mojo::execute);
        mojo.bindingsFile = Files.writeString(base.resolve("bindings"),
                "src/test/resources/One.citrus.yaml variable:greeting template:print").toFile();
        assertDoesNotThrow(mojo::execute);
        Files.writeString(first, yaml.replace("greeting", "typo"));
        assertThrows(MojoFailureException.class, mojo::execute);
        Files.writeString(first, yaml);
        Files.writeString(dir.resolve("Two.citrus.yaml"), yaml);
        assertThrows(MojoFailureException.class, mojo::execute);
        Files.writeString(mojo.bindingsFile.toPath(), "src/test/resources/One.citrus.yaml unknown:foo");
        assertThrows(MojoExecutionException.class, mojo::execute);
    }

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

    @Test
    void scansModulesAndChecksExactExceptions(@TempDir Path base) throws Exception {
        var mojo = new LintMojo();
        var log = mock(Log.class);
        mojo.setLog(log);
        mojo.basedir = base.toFile();
        mojo.testSourceTree = base.toFile();
        Path first = Files.createDirectories(base.resolve("one/src/test/resources"));
        Path second = Files.createDirectories(base.resolve("two/src/test/resources"));
        Files.writeString(first.resolve("BadTest.xml"), "<");
        Files.writeString(Files.createDirectories(base.resolve("target/copy/src/test/resources")).resolve("BadTest.xml"), "<");
        Files.writeString(second.resolve("GoodTest.xml"), "<test name='ok'><actions/></test>");
        String yaml = "name: Order\nactions:\n  - echo:\n      message: '${id}'\n";
        Files.writeString(first.resolve("Order.citrus.yaml"), yaml);
        mojo.excludesFile = Files.writeString(base.resolve("exclude"), "# invalid\none/src/test/resources/BadTest.xml").toFile();
        assertThrows(MojoFailureException.class, mojo::execute);
        verify(log).info(contains("Analyzing 1 YAML and 1 XML"));
        var lines = org.mockito.ArgumentCaptor.forClass(CharSequence.class);
        verify(log).error(lines.capture());
        mojo.baselineFile = Files.writeString(base.resolve("baseline"), lines.getValue()).toFile();
        assertDoesNotThrow(mojo::execute);
        Path another = Files.writeString(second.resolve("Order.citrus.yaml"), yaml);
        assertThrows(MojoFailureException.class, mojo::execute);
        Files.delete(another);
        Files.delete(first.resolve("Order.citrus.yaml"));
        assertThrows(MojoFailureException.class, mojo::execute);
        Files.delete(first.resolve("BadTest.xml"));
        assertThrows(MojoExecutionException.class, mojo::execute);
    }

    @Test
    void appliesCustomRulesFromPluginClasspath(@TempDir Path base, @TempDir Path classpath) throws Throwable {
        var mojo = new LintMojo();
        var log = mock(Log.class);
        mojo.setLog(log);
        mojo.basedir = base.toFile();
        Files.writeString(Files.createDirectories(base.resolve("src/test/resources")).resolve("Order.citrus.yaml"),
                "name: Order\nactions:\n  - echo: {message: HELLO}\n");
        mojo.failOnWarning = true;
        assertDoesNotThrow(mojo::execute);
        withRule(classpath, () -> assertThrows(MojoFailureException.class, mojo::execute));
        verify(log).warn(contains("warning [shouting-echo] Do not shout"));
    }

    private static void withRule(Path classpath, Executable test) throws Throwable {
        var directory = Files.createDirectories(classpath.resolve("META-INF/citrus/lint/rule"));
        Files.writeString(directory.resolve("shouting-echo"), "type=" + ShoutingRule.class.getName());
        var thread = Thread.currentThread();
        var original = thread.getContextClassLoader();
        try (var loader = new URLClassLoader(new URL[] {classpath.toUri().toURL()}, original)) {
            thread.setContextClassLoader(loader);
            test.execute();
        } finally {
            thread.setContextClassLoader(original);
        }
    }

    public static class ShoutingRule implements LintRule {
        @Override
        public String id() {
            return "shouting-echo";
        }

        @Override
        public Rule.Severity severity() {
            return Rule.Severity.WARNING;
        }

        @Override
        public String description() {
            return "Flags echo messages in upper case";
        }

        @Override
        public List<Diagnostic> analyze(LintRuleContext context) {
            return context.file().actions().stream()
                    .filter(action -> action.kind().equals("echo"))
                    .flatMap(action -> action.field("message").stream())
                    .filter(message -> message.text().equals(message.text().toUpperCase(Locale.ROOT)))
                    .map(message -> context.diagnostic(severity(), id(), message.span(), "Do not shout"))
                    .toList();
        }
    }
}
