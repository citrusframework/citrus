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

package org.citrusframework.base.report;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.citrusframework.CitrusSettings;
import org.citrusframework.TestAction;
import org.citrusframework.TestActionResult;
import org.citrusframework.base.DefaultTestCase;
import org.citrusframework.context.TestContext;
import org.citrusframework.context.TestContextFactory;
import org.citrusframework.exceptions.TestCaseFailedException;
import org.citrusframework.report.TestActionListener;
import org.citrusframework.util.TestUtils;
import org.yaml.snakeyaml.Yaml;

/**
 * Runs a real test case with a flow reporter and gives access to the recorded report.
 */
final class FlowReportFixture {

    final TestFlowReporter reporter;
    final DefaultTestCase test = new DefaultTestCase();
    final TestContext context = TestContextFactory.newInstance().getObject();

    FlowReportFixture(String name, TestAction... actions) {
        this(new TestFlowReporter(), name, actions);
    }

    /** Uses a reporter that several tests share. */
    FlowReportFixture(TestFlowReporter reporter, String name, TestAction... actions) {
        this.reporter = reporter;
        test.setName(name);
        for (TestAction action : actions) {
            test.addTestAction(action);
        }
        context.setVariable(CitrusSettings.getTestNameVariable(), name);
        context.setVariable(CitrusSettings.getTestIdVariable(), TestUtils.getTestId(test));
        context.getTestListeners().addTestListener(reporter);
        context.getTestActionListeners().addTestActionListener(reporter);
    }

    FlowReportFixture listener(TestActionListener listener) {
        context.getTestActionListeners().addTestActionListener(listener);
        return this;
    }

    FlowReportFixture execute() {
        try {
            test.execute(context);
        } catch (TestCaseFailedException ignored) {
            // the recorded result is asserted by the tests
        }
        try {
            test.finish(context);
        } catch (TestCaseFailedException ignored) {
            // the recorded result is asserted by the tests
        }
        return this;
    }

    TestFlowReporter.ReportEntry entry() {
        return reporter.getFlowReport().get(test.getName()).orElseThrow();
    }

    TestActionResult action(int index) {
        return entry().getActions().get(index);
    }

    /** Parses the JSON report of the test. JSON is valid YAML, so one parser gives comparable structures. */
    Map<String, Object> json() {
        return new Yaml().load(entry().toJson());
    }

    /** Parses the YAML report of the test. */
    Map<String, Object> yaml() {
        return new Yaml().load(entry().toYaml());
    }

    /** Removes the start time and the duration of all steps of a parsed report, because they are different in each run. */
    static Object withoutTimes(Object report) {
        if (report instanceof List<?> list) {
            return list.stream().map(FlowReportFixture::withoutTimes).toList();
        }
        if (report instanceof Map<?, ?> map) {
            Map<Object, Object> result = new LinkedHashMap<>();
            map.forEach((name, value) -> {
                if (!"startTime".equals(name) && !"duration".equals(name)) {
                    result.put(name, withoutTimes(value));
                }
            });
            return result;
        }
        return report;
    }

    static TestAction step(String name) {
        return step(name, context -> {
        });
    }

    static TestAction step(String name, Consumer<TestContext> logic) {
        return new TestAction() {
            @Override
            public void execute(TestContext context) {
                logic.accept(context);
            }

            @Override
            public String getName() {
                return name;
            }
        };
    }

    /** The paths of the steps of each iteration, relative to the container. */
    static List<List<String>> stepsPerIteration(TestActionResult container) {
        return container.getIterations().stream()
                .map(iteration -> steps(container, iteration.getActions()))
                .toList();
    }

    /** The paths of the direct steps, relative to the container. */
    static List<String> steps(TestActionResult container) {
        return steps(container, container.getActions());
    }

    private static List<String> steps(TestActionResult container, List<TestActionResult> actions) {
        return actions.stream()
                .map(TestActionResult::getPath)
                .map(path -> path.substring((container.getPath() + ".actions.").length()))
                .toList();
    }
}
