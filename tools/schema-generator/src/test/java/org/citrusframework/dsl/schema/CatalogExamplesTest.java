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

package org.citrusframework.dsl.schema;

import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.citrusframework.context.TestContext;
import org.citrusframework.context.TestContextFactory;
import org.citrusframework.functions.FunctionUtils;
import org.citrusframework.message.DefaultMessage;
import org.citrusframework.validation.matcher.ValidationMatcherUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * Executes the function and validation matcher examples of the catalog, so that users can copy them into a test.
 */
public class CatalogExamplesTest {

    /** Functions that need a Kubernetes cluster or a user provided file. */
    private static final Set<String> EXTERNAL_FUNCTIONS = Set.of(
            "resolveExternalServiceUrl", "serviceClusterIp", "readFile");

    private static final String DEFAULT_VALUE = "sample";

    /** Received values that satisfy the matcher examples, for matchers that do not accept the default value. */
    private static final Map<String, String> RECEIVED_VALUES = Map.ofEntries(
            Map.entry("allOf", "hello world"),
            Map.entry("anyOf", "OK"),
            Map.entry("assertThat", "OK"),
            Map.entry("assertj", "7"),
            Map.entry("dateRange", "06.01.2025"),
            Map.entry("empty", ""),
            Map.entry("greaterThan", "7"),
            Map.entry("greaterThanOrEqualTo", "7"),
            Map.entry("isNumber", "7"),
            Map.entry("isUUIDv4", "3f2b8c1e-5d4a-4b6f-9a7e-1c2d3e4f5a6b"),
            Map.entry("isWeekday", "06.01.2025"),
            Map.entry("lowerThan", "0"),
            Map.entry("lowerThanOrEqualTo", "0"),
            Map.entry("matchesDatePattern", "01.01.2025"),
            Map.entry("matchesXml", "<root/>")
    );

    private TestContext context;

    @BeforeEach
    public void setup() {
        context = TestContextFactory.newInstance().getObject();
        context.getMessageStore().storeMessage("myRequest", new DefaultMessage("Hello Citrus"));
        context.setVariable("sample", DEFAULT_VALUE);
    }

    @TestFactory
    public Stream<DynamicTest> shouldExecuteFunctionExamples() {
        return new Catalog().getFunctionsCatalog().entrySet().stream()
                .filter(entry -> !EXTERNAL_FUNCTIONS.contains(entry.getKey()))
                .map(entry -> entry.getValue().example())
                .map(example -> DynamicTest.dynamicTest(example,
                        () -> FunctionUtils.resolveFunction(example, context)));
    }

    @TestFactory
    public Stream<DynamicTest> shouldExecuteMatcherExamples() {
        return new Catalog().getValidationMatcherCatalog().entrySet().stream()
                .flatMap(entry -> Stream.of(entry.getValue().example().split("(?<=@) or (?=@)"))
                        .map(example -> DynamicTest.dynamicTest(example,
                                () -> ValidationMatcherUtils.resolveValidationMatcher(
                                        "field", receivedValue(entry.getKey()), example, context))));
    }

    private static String receivedValue(String matcherName) {
        return "null".equals(matcherName) ? null : RECEIVED_VALUES.getOrDefault(matcherName, DEFAULT_VALUE);
    }
}
