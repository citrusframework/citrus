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

package org.citrusframework.report;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.VariableNullValueException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Verifies that a test context tells its listeners about each variable that is set.
 */
class TestVariableListenerTest {

    private final TestContext context = new TestContext();
    private final List<String> events = new ArrayList<>();

    @Test
    void shouldTellNameAndValue() {
        context.getTestActionListeners().addTestActionListener(new Recorder());

        context.setVariable("orderId", 42);
        context.setVariable("${user}", "joe");

        assertThat(events).containsExactly("orderId=42", "user=joe");
    }

    @Test
    void shouldTellAfterVariableIsStored() {
        context.getTestActionListeners().addTestActionListener(new Recorder() {
            @Override
            public void onVariableSet(String name, Object value, TestContext source) {
                assertThat(source).isSameAs(context);
                events.add(source.getVariable(name));
            }
        });

        context.setVariable("user", "joe");

        assertThat(events).containsExactly("joe");
    }

    @Test
    void shouldTellEachOfSeveralVariables() {
        context.getTestActionListeners().addTestActionListener(new Recorder());
        Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("a", "1");
        variables.put("b", null);

        context.addVariables(variables);
        context.addVariables(new String[] {"c", "d"}, new Object[] {"3", null});

        assertThat(events).containsExactly("a=1", "b=", "c=3");
    }

    @Test
    void shouldNotTellAboutRejectedVariable() {
        context.getTestActionListeners().addTestActionListener(new Recorder());

        assertThatThrownBy(() -> context.setVariable("user", null)).isInstanceOf(VariableNullValueException.class);

        assertThat(events).isEmpty();
    }

    @Test
    void shouldContinueAfterFailingListener() {
        context.getTestActionListeners().addTestActionListener(new Recorder() {
            @Override
            public void onVariableSet(String name, Object value, TestContext source) {
                throw new IllegalStateException("Failed with " + value);
            }
        });
        context.getTestActionListeners().addTestActionListener(new Recorder());

        context.setVariable("user", "joe");

        assertThat(context.getVariable("user")).isEqualTo("joe");
        assertThat(events).containsExactly("user=joe");
    }

    @Test
    void shouldSkipOtherListeners() {
        context.getTestActionListeners().addTestActionListener(new AbstractTestActionListener() {
        });

        context.setVariable("user", "joe");

        assertThat(context.getVariable("user")).isEqualTo("joe");
    }

    @Test
    void shouldSetVariableWithoutListeners() {
        context.setTestActionListeners(null);

        context.setVariable("user", "joe");

        assertThat(context.getVariable("user")).isEqualTo("joe");
    }

    private class Recorder extends AbstractTestActionListener implements TestVariableListener {
        @Override
        public void onVariableSet(String name, Object value, TestContext source) {
            events.add(name + "=" + value);
        }
    }
}
