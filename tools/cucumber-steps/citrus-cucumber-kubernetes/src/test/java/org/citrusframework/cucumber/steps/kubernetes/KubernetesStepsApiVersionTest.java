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

package org.citrusframework.cucumber.steps.kubernetes;

import java.util.List;
import java.util.Locale;

import io.cucumber.datatable.DataTable;
import io.cucumber.datatable.DataTableTypeRegistry;
import io.cucumber.datatable.DataTableTypeRegistryTableConverter;
import org.citrusframework.Citrus;
import org.citrusframework.DefaultCitrusContextProvider;
import org.citrusframework.TestCaseRunner;
import org.citrusframework.TestActionBuilder;
import org.citrusframework.base.annotations.CitrusAnnotations;
import org.citrusframework.context.TestContext;
import org.citrusframework.kubernetes.actions.VerifyCustomResourceAction;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

/**
 * Verifies that the custom resource step configuration accepts core Kubernetes apiVersions
 * without a group (e.g. {@code v1}).
 */
public class KubernetesStepsApiVersionTest {

    private KubernetesSteps steps;

    private TestCaseRunner runner;

    private final Citrus citrus = Citrus.newInstance(new DefaultCitrusContextProvider());

    @BeforeEach
    public void injectResources() {
        TestContext context = citrus.getCitrusContext().createTestContext();
        steps = new KubernetesSteps();
        runner = Mockito.mock(TestCaseRunner.class);

        CitrusAnnotations.injectAll(steps, citrus, context);
        CitrusAnnotations.injectTestRunner(steps, runner);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void shouldAcceptCoreApiVersionWithoutGroup() {
        Assertions.assertDoesNotThrow(() -> steps.resourceShouldMatchConditionWithConfiguration("Ready", customResourceConfiguration(
                List.of("kind", "ConfigMap"),
                List.of("apiVersion", "v1"),
                List.of("name", "my-configmap"))));

        ArgumentCaptor<TestActionBuilder> builderCaptor = ArgumentCaptor.forClass(TestActionBuilder.class);
        Mockito.verify(runner).run(builderCaptor.capture());
        Assertions.assertEquals(VerifyCustomResourceAction.class, builderCaptor.getValue().build().getClass());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void shouldAcceptGroupedApiVersion() {
        Assertions.assertDoesNotThrow(() -> steps.resourceShouldMatchConditionWithConfiguration("Ready", customResourceConfiguration(
                List.of("kind", "MyResource"),
                List.of("apiVersion", "apps.example.com/v1"),
                List.of("name", "my-resource"))));

        ArgumentCaptor<TestActionBuilder> builderCaptor = ArgumentCaptor.forClass(TestActionBuilder.class);
        Mockito.verify(runner).run(builderCaptor.capture());
        Assertions.assertEquals(VerifyCustomResourceAction.class, builderCaptor.getValue().build().getClass());
    }

    private DataTable customResourceConfiguration(List<String>... entries) {
        return DataTable.create(List.of(entries),
                new DataTableTypeRegistryTableConverter(new DataTableTypeRegistry(Locale.ENGLISH)));
    }
}
