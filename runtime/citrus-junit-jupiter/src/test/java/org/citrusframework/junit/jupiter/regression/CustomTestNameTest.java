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

package org.citrusframework.junit.jupiter.regression;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.platform.engine.discovery.DiscoverySelectors;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Regression test for the test loader replacing the name in the {@code @CitrusTest} annotation by the method name.
 */
class CustomTestNameTest {

    @Test
    void shouldUseNameOfAnnotation() {
        assertEquals(List.of("Create order"), run("named"));
    }

    @Test
    void shouldUseMethodNameWithoutCustomName() {
        assertEquals(List.of("CustomTestNameSample.unnamed"), run("unnamed"));
    }

    @Test
    void shouldKeepInvocationsOfNamedTestApart() {
        List<String> names = run("namedRows", String.class);

        assertEquals(2, names.size());
        assertEquals("Cancel order ([1] first)", names.get(0).replace("\"", ""));
        assertEquals("Cancel order ([2] second)", names.get(1).replace("\"", ""));
    }

    private static List<String> run(String methodName, Class<?>... parameterTypes) {
        CustomTestNameSample.STARTED.clear();
        CustomTestNameSample.RESULTS.clear();
        LauncherFactory.create().execute(LauncherDiscoveryRequestBuilder.request()
                .selectors(DiscoverySelectors.selectMethod(CustomTestNameSample.class, methodName, parameterTypes))
                .build());

        assertEquals(CustomTestNameSample.STARTED, CustomTestNameSample.RESULTS);
        return List.copyOf(CustomTestNameSample.STARTED);
    }
}
