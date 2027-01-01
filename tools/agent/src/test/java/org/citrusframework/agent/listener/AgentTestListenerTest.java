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

package org.citrusframework.agent.listener;

import org.citrusframework.CitrusContext;
import org.citrusframework.TestAction;
import org.citrusframework.agent.util.JsonSupport;
import org.citrusframework.base.DefaultTestCase;
import org.citrusframework.context.TestContext;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

public class AgentTestListenerTest {

    @Test
    public void forwardsFlowReportCallbacks() {
        AgentTestListener listener = new AgentTestListener();
        TestContext context = CitrusContext.create().createTestContext();
        context.getTestListeners().addTestListener(listener);
        context.getTestActionListeners().addTestActionListener(listener);

        DefaultTestCase test = new DefaultTestCase();
        test.setName("agent-flow");
        test.addTestAction(step("run"));
        test.addTestAction(new TestAction() {
            @Override
            public void execute(TestContext context) {
            }

            @Override
            public boolean isDisabled(TestContext context) {
                return true;
            }

            @Override
            public String getName() {
                return "off";
            }
        });

        test.execute(context);
        test.finish(context);

        JsonNode report = JsonSupport.json().readTree(listener.getJsonReport());
        JsonNode actions = report.get(0).get("actions");
        Assertions.assertEquals(2, actions.size());
        Assertions.assertEquals("SUCCESS", actions.get(0).get("status").stringValue());
        Assertions.assertTrue(actions.get(0).get("startTime").isString());
        Assertions.assertTrue(actions.get(0).get("duration").isNumber());
        Assertions.assertEquals("SKIP", actions.get(1).get("status").stringValue());
        Assertions.assertFalse(actions.get(1).has("startTime"));
        Assertions.assertFalse(actions.get(1).has("duration"));
    }

    private static TestAction step(String name) {
        return new TestAction() {
            @Override
            public void execute(TestContext context) {
            }

            @Override
            public String getName() {
                return name;
            }
        };
    }
}
