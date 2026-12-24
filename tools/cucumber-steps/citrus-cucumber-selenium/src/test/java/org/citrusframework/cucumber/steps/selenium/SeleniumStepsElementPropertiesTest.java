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

package org.citrusframework.cucumber.steps.selenium;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.cucumber.datatable.DataTable;
import io.cucumber.datatable.DataTableTypeRegistry;
import io.cucumber.datatable.DataTableTypeRegistryTableConverter;
import org.citrusframework.Citrus;
import org.citrusframework.DefaultCitrusContextProvider;
import org.citrusframework.TestCaseRunner;
import org.citrusframework.TestActionBuilder;
import org.citrusframework.base.annotations.CitrusAnnotations;
import org.citrusframework.context.TestContext;
import org.citrusframework.selenium.actions.FindElementAction;
import org.citrusframework.selenium.endpoint.SeleniumBrowser;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

/**
 * Verifies that element attribute and style expressions given to the "page should display
 * element ... having" step keep empty values and values containing an equals sign, instead
 * of failing with an {@code ArrayIndexOutOfBoundsException}.
 */
public class SeleniumStepsElementPropertiesTest {

    private SeleniumSteps steps;

    private TestCaseRunner runner;

    private final SeleniumBrowser seleniumBrowser = Mockito.mock(SeleniumBrowser.class);

    private final Citrus citrus = Citrus.newInstance(new DefaultCitrusContextProvider());

    @BeforeEach
    public void injectResources() {
        TestContext context = citrus.getCitrusContext().createTestContext();
        steps = new SeleniumSteps();
        runner = Mockito.mock(TestCaseRunner.class);

        CitrusAnnotations.injectAll(steps, citrus, context);
        CitrusAnnotations.injectTestRunner(steps, runner);
        citrus.getCitrusContext().bind("seleniumBrowser", seleniumBrowser);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void shouldAcceptAttributeWithEmptyValue() {
        steps.setBrowser("seleniumBrowser");

        Assertions.assertDoesNotThrow(() -> steps.shouldDisplay("id", "submit", dataTable(
                List.of("attributes", "disabled="))));

        FindElementAction action = capturedFindElementAction();
        Assertions.assertEquals(Map.of("disabled", ""), action.getAttributes());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void shouldKeepAttributeValueContainingEquals() {
        steps.setBrowser("seleniumBrowser");

        Assertions.assertDoesNotThrow(() -> steps.shouldDisplay("id", "submit", dataTable(
                List.of("attributes", "data-filter=a=b"))));

        FindElementAction action = capturedFindElementAction();
        Assertions.assertEquals(Map.of("data-filter", "a=b"), action.getAttributes());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void shouldAcceptStyleWithEmptyValue() {
        steps.setBrowser("seleniumBrowser");

        Assertions.assertDoesNotThrow(() -> steps.shouldDisplay("id", "submit", dataTable(
                List.of("styles", "height="))));

        FindElementAction action = capturedFindElementAction();
        Assertions.assertEquals(Map.of("height", ""), action.getStyles());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void shouldKeepOrdinaryAttributesAndStyles() {
        steps.setBrowser("seleniumBrowser");

        Assertions.assertDoesNotThrow(() -> steps.shouldDisplay("id", "submit", dataTable(
                List.of("attributes", "data-test=submit"),
                List.of("styles", "color=blue"))));

        FindElementAction action = capturedFindElementAction();
        Assertions.assertEquals(Map.of("data-test", "submit"), action.getAttributes());
        Assertions.assertEquals(Map.of("color", "blue"), action.getStyles());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private FindElementAction capturedFindElementAction() {
        ArgumentCaptor<TestActionBuilder> builderCaptor = ArgumentCaptor.forClass(TestActionBuilder.class);
        Mockito.verify(runner).run(builderCaptor.capture());
        return (FindElementAction) builderCaptor.getValue().build();
    }

    private DataTable dataTable(List<String>... entries) {
        return DataTable.create(List.of(entries),
                new DataTableTypeRegistryTableConverter(new DataTableTypeRegistry(Locale.ENGLISH)));
    }
}
