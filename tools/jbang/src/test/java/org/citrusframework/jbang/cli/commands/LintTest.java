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

package org.citrusframework.jbang.cli.commands;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import org.citrusframework.jbang.cli.CitrusJBangMain;
import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.rules.Rule;
import org.citrusframework.lint.spi.LintRule;
import org.citrusframework.lint.spi.LintRuleContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LintTest extends CommandTest {

    @Test
    void returnsIndependentExitCodesAndPrintsSharedReport(@TempDir Path dir) throws IOException {
        String invalid = Files.writeString(dir.resolve("invalid.yaml"),
                "name: bad\nactions:\n  - echo: {message: '${first} ${second}'}").toString();
        String valid = Files.writeString(dir.resolve("valid.xml"),
                "<test name='ok'><actions><echo><message>ok</message></echo></actions></test>").toString();
        String warning = Files.writeString(dir.resolve("duplicate.xml"),
                "<test name='warn'><variables><variable name='id' value='a'/><variable name='id' value='b'/></variables>"
                        + "<actions><echo><message>ok</message></echo></actions></test>").toString();
        String endpoints = Files.writeString(dir.resolve("endpoints.xml"),
                "<test name='warn'><actions><receive endpoint='a'/><receive endpoint='b'/></actions></test>").toString();
        String missing = dir.resolve("missing.yaml").toString();

        var main = new CitrusJBangMain().withPrinter(printer);
        assertEquals(1, main.execute("lint", invalid));
        assertTrue(printer.getOutput().contains("[variable-undefined]"), printer::getOutput);
        assertEquals(2, main.execute("lint", missing));
        assertEquals(2, main.execute("lint", "--bad-option"));
        assertEquals(2, main.execute("lint", "--fail-on-error=maybe", valid));
        assertEquals(0, main.execute("lint", valid));
        assertEquals(0, main.execute("lint", "--fail-on-error=false", invalid));
        assertEquals(0, main.execute("lint", warning));
        assertEquals(1, main.execute("lint", "--fail-on-warning=true", warning));
        assertEquals(0, main.execute("lint", "--fail-on-warning=true",
                "--external-variable", "first", "--external-variable", "second",
                "--external-endpoint", "a", "--external-endpoint", "b",
                invalid, endpoints), printer::getOutput);
        assertTrue(printer.getOutput().contains("Analyzing 1 YAML and 1 XML test files"));
        assertEquals(2, main.execute("lint", missing));
        assertEquals(0, main.execute("--version"));
    }

    @Test
    void resolvesTemplatesFromBothResourceRoots(@TempDir Path dir) throws IOException {
        var one = Files.createDirectory(dir.resolve("one"));
        var two = Files.createDirectory(dir.resolve("two"));
        Files.writeString(one.resolve("first.yaml"), "name: first\nactions: [{echo: {message: one}}]");
        Files.writeString(two.resolve("second.yaml"), "name: second\nactions: [{echo: {message: two}}]");
        var caller = Files.writeString(dir.resolve("caller.yaml"), """
                name: caller
                actions:
                  - apply-template: {file: 'classpath:first.yaml'}
                  - apply-template: {file: 'classpath:second.yaml'}
                """);

        assertEquals(0, new CitrusJBangMain().withPrinter(printer).execute("lint",
                "--resource-root", one.toString(), "--resource-root", two.toString(),
                caller.toString()), printer::getOutput);
        assertTrue(printer.getOutput().contains("Analyzed 3 files"), printer::getOutput);
    }

    @Test
    void supportsHelpAndDefaultSources() {
        createCitrusJBangMain(0).execute("lint", "--help");
        createCitrusJBangMain(0).execute("lint", "--fail-on-error=false");
        assertTrue(printer.getOutput().contains("Analyzed "));
    }

    @Test
    void appliesCustomRulesFromClasspath(@TempDir Path dir, @TempDir Path classpath) throws Throwable {
        String file = Files.writeString(dir.resolve("Order.citrus.yaml"),
                "name: Order\nactions:\n  - echo: {message: HELLO}\n").toString();
        withRule(classpath, () -> assertEquals(1, new CitrusJBangMain().withPrinter(printer)
                .execute("lint", "--fail-on-warning=true", file), printer::getOutput));
        assertTrue(printer.getOutput().contains("warning [shouting-echo] Do not shout"), printer::getOutput);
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
