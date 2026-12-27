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

import java.lang.reflect.Field;

import org.aesh.command.option.Option;
import org.citrusframework.jbang.cli.CitrusJBangMain;
import org.citrusframework.jbang.cli.JsonSupport;
import org.citrusframework.jbang.cli.StringPrinter;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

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
    public void shouldShowStringDefaultValue() throws Exception {
        Assertions.assertEquals("dd.MM.yyyy", getProperty("validationMatcher:isWeekday", "dateFormat").get("defaultValue").stringValue());
    }

    @Test
    public void shouldShowNumberDefaultValue() throws Exception {
        Assertions.assertEquals("5000", getProperty("endpoint:http-client", "timeout").get("defaultValue").stringValue());
    }

    @Test
    public void shouldShowBooleanDefaultValue() throws Exception {
        Assertions.assertEquals("true", getProperty("endpoint:graphql-client", "strict").get("defaultValue").stringValue());
    }

    @Test
    public void shouldNotShowDefaultValueWhenCatalogDefinesNone() throws Exception {
        Assertions.assertFalse(getProperty("endpoint:http-client", "requestUrl").has("defaultValue"));
    }

    private JsonNode getProperty(String component, String property) throws Exception {
        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("doc", "--json", component);

        return JsonSupport.json().readTree(printer.getOutput()).get("properties").valueStream()
                .filter(node -> property.equals(node.get("name").stringValue()))
                .findFirst()
                .orElseThrow();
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
    public void shouldShowFunctionSyntaxAndExample() {
        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("doc", "function:changeDate");

        Assertions.assertTrue(printer.getOutput().contains("Syntax: citrus:changeDate(value, offset, dateFormat)"));
        Assertions.assertTrue(printer.getOutput().contains("Example: citrus:changeDate('01.01.2025', '+1d', 'dd.MM.yyyy')"));
    }

    @Test
    public void shouldShowValidationMatcherSyntaxAndExampleAsJson() {
        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("doc", "--json", "validationMatcher:isWeekday");

        JsonNode result = JsonSupport.json().readTree(printer.getOutput());
        Assertions.assertEquals("@isWeekday(weekday)@ or @isWeekday(weekday('dateFormat'))@", result.path("syntax").asString());
        Assertions.assertEquals("@isWeekday(MONDAY('dd.MM.yyyy'))@", result.path("example").asString());
    }

    @Test
    public void shouldNotShowSyntaxForAction() {
        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("doc", "--json", "print");

        JsonNode result = JsonSupport.json().readTree(printer.getOutput());
        Assertions.assertFalse(result.has("syntax"));
        Assertions.assertFalse(result.has("example"));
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

    @Test
    public void shouldShowExamples() {
        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("doc", "--example", "action:send");

        String output = printer.getOutput();
        Assertions.assertTrue(output.contains("# Examples of the send"),
                "Expected examples header, got: " + output);
    }

    @Test
    public void shouldShowExamplesInJsonFormat() {
        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("doc", "--example", "--json", "action:send");

        String output = printer.getOutput();
        Assertions.assertTrue(output.contains("\"name\""), "Expected JSON name field, got: " + output);
        Assertions.assertTrue(output.contains("\"kind\""), "Expected JSON kind field, got: " + output);
        Assertions.assertTrue(output.contains("\"count\""), "Expected JSON count field, got: " + output);
        Assertions.assertTrue(output.contains("\"samples\""), "Expected JSON samples field, got: " + output);
    }

    @Test
    public void shouldShowExamplesWithLimit() {
        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("doc", "--example", "--limit", "1", "action:send");

        String output = printer.getOutput();
        Assertions.assertTrue(output.contains("# Examples of the send"),
                "Expected examples header, got: " + output);
        Assertions.assertFalse(output.contains("---"),
                "Expected at most 1 example (no separator), got: " + output);
    }

    @Test
    public void shouldFailExampleForUnknownComponent() {
        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("doc", "--example", "nonexistent-xyz-component");
    }

    @Test
    public void shouldListAllKinds() {
        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("doc", "--list");

        String output = printer.getOutput();
        Assertions.assertTrue(output.contains("Test Action"));
        Assertions.assertTrue(output.contains("Endpoint"));
        Assertions.assertTrue(output.contains("send"));
        Assertions.assertTrue(output.contains("http-client"));
        Assertions.assertTrue(output.matches("(?s).*Test Action \\(\\d+\\):.*"), output);
        Assertions.assertTrue(output.matches("(?s).*Endpoint \\(\\d+\\):.*"), output);
    }

    @Test
    public void shouldListKindFilter() {
        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("doc", "--list", "--filter", "action");

        String output = printer.getOutput();
        Assertions.assertTrue(output.contains("Test Action"));
        Assertions.assertTrue(output.contains("send"));
        Assertions.assertFalse(output.contains("http-client"));
    }

    @Test
    public void shouldListJson() {
        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("doc", "--list", "--json");

        String output = printer.getOutput();
        Assertions.assertTrue(output.contains("\"actions\""));
        Assertions.assertTrue(output.contains("\"endpoints\""));
        Assertions.assertTrue(output.contains("\"send\""));
        Assertions.assertTrue(output.contains("\"http-client\""));
        Assertions.assertDoesNotThrow(() -> JsonSupport.json().readTree(output));
    }

    @Test
    public void shouldListKindFilterIgnoreCaseAndPlural() {
        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("doc", "--list", "--filter", "ACTIONS");

        String output = printer.getOutput();
        Assertions.assertTrue(output.contains("Test Action"));
        Assertions.assertTrue(output.contains("send"));
        Assertions.assertFalse(output.contains("http-client"));
    }

    @Test
    public void shouldListFilteredJson() {
        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("doc", "--list", "--json", "--filter", "endpoint");

        String output = printer.getOutput();
        Assertions.assertTrue(output.contains("\"endpoints\""));
        Assertions.assertFalse(output.contains("\"actions\""));
        Assertions.assertDoesNotThrow(() -> JsonSupport.json().readTree(output));
        Assertions.assertEquals(1, JsonSupport.json().readTree(output).properties().size());
    }

    @Test
    public void shouldFailListWithUnknownKindFilter() {
        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("doc", "--list", "--filter", "bogus");
        Assertions.assertTrue(printer.getOutput().contains("Unknown kind"));
    }

    @Test
    public void shouldFailListWithConflictingOptions() {
        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("doc", "--list", "--example");

        CitrusJBangMain urlMain = createCitrusJBangMain(1);
        urlMain.execute("doc", "--list", "--url");
    }

    @Test
    public void shouldFailWithoutNameOrList() {
        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("doc");
    }

    @Test
    public void shouldFailListWithNameArgument() {
        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("doc", "send", "--list");
    }

    @Test
    public void shouldDescribeKindFilterInHelp() throws Exception {
        Field filterField = Doc.class.getDeclaredField("filter");
        Option option = filterField.getAnnotation(Option.class);

        Assertions.assertTrue(option.description().contains("kind when used with --list"), option.description());
    }

    @Test
    public void shouldResolveGroupedActionNameFromList() throws Exception {
        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("doc", "--list", "--json", "--filter", "action");

        JsonNode actions = JsonSupport.json().readTree(printer.getOutput()).get("actions");
        String groupedName = actions.asArray().valueStream()
                .map(JsonNode::stringValue)
                .filter(action -> action.contains(":"))
                .findFirst()
                .orElseThrow();

        printer = new StringPrinter();
        main.execute("doc", groupedName);

        Assertions.assertTrue(printer.getOutput().contains("Test Action"), printer.getOutput());
        Assertions.assertTrue(printer.getOutput().contains(groupedName), printer.getOutput());
    }
}
