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

import org.citrusframework.jbang.cli.CitrusJBangMain;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class DocTest extends CommandTest {

    @Test
    public void shouldShowDocForAction() {
        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("doc", "print");

        Assertions.assertTrue(printer.getOutput().contains("Test Action"));
        Assertions.assertTrue(printer.getOutput().contains("print"));
        Assertions.assertTrue(printer.getOutput().contains("Properties"));
    }

    @Test
    public void shouldShowDocForEndpointWithKindPrefix() {
        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("doc", "endpoint:http-client");

        Assertions.assertTrue(printer.getOutput().contains("Endpoint"));
        Assertions.assertTrue(printer.getOutput().contains("http-client"));
        Assertions.assertTrue(printer.getOutput().contains("Properties"));
    }

    @Test
    public void shouldShowDocForActionWithKindPrefix() {
        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("doc", "action:send");

        Assertions.assertTrue(printer.getOutput().contains("Test Action"));
        Assertions.assertTrue(printer.getOutput().contains("send"));
    }

    @Test
    public void shouldSearchAcrossKinds() {
        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("doc", "send");

        Assertions.assertTrue(printer.getOutput().contains("Test Action"));
        Assertions.assertTrue(printer.getOutput().contains("send"));
    }

    @Test
    public void shouldShowMavenDependency() {
        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("doc", "endpoint:http-client");

        Assertions.assertTrue(printer.getOutput().contains("Maven dependency:"));
        Assertions.assertTrue(printer.getOutput().contains("<artifactId>"));
    }

    @Test
    public void shouldOutputJson() {
        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("doc", "--json", "print");

        Assertions.assertTrue(printer.getOutput().contains("\"kind\""));
        Assertions.assertTrue(printer.getOutput().contains("\"name\""));
        Assertions.assertTrue(printer.getOutput().contains("\"properties\""));
    }

    @Test
    public void shouldFilterProperties() {
        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("doc", "--filter", "message", "print");

        Assertions.assertTrue(printer.getOutput().contains("message"));
    }

    @Test
    public void shouldShowUrl() {
        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("doc", "--url", "send");

        String output = printer.getOutput();
        Assertions.assertTrue(
                output.contains("https://citrusframework.org/citrus/reference/html/") ||
                output.contains("No documentation URL found"),
                "Expected URL output or not-found message, got: " + output);
    }

    @Test
    public void shouldFailForUnknownComponent() {
        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("doc", "nonexistent-xyz-component");
    }

    @Test
    public void shouldSuggestAlternatives() {
        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("doc", "htt");

        Assertions.assertTrue(printer.getOutput().contains("Did you mean"));
    }
}
