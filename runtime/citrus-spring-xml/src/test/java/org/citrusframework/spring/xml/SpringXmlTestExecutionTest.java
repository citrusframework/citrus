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

package org.citrusframework.spring.xml;

import java.util.concurrent.atomic.AtomicInteger;

import org.citrusframework.Citrus;
import org.citrusframework.TestAction;
import org.citrusframework.TestActor;
import org.citrusframework.TestCase;
import org.citrusframework.actions.ReceiveTimeoutAction;
import org.citrusframework.container.Async;
import org.citrusframework.container.Template;
import org.citrusframework.context.TestContext;
import org.citrusframework.endpoint.direct.DirectEndpoint;
import org.citrusframework.endpoint.direct.DirectEndpointBuilder;
import org.citrusframework.exceptions.TestCaseFailedException;
import org.citrusframework.message.DefaultMessage;
import org.citrusframework.message.DefaultMessageQueue;
import org.citrusframework.report.AbstractTestActionListener;
import org.citrusframework.server.Server;
import org.citrusframework.spring.CitrusSpringContextProvider;
import org.citrusframework.spring.SpringXmlTestLoader;
import org.citrusframework.spring.config.CitrusSpringConfig;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.citrusframework.util.TestUtils.waitForCompletion;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;

class SpringXmlTestExecutionTest {

    private static final String CORE_TEST = "SpringXmlCoreActionsTest";

    @Test
    void shouldExecuteCoreActionsWithParentAndTestLocalBeans() {
        try (var parentContext = createParentContext()) {
            parentContext.refresh();

            Citrus citrus = Citrus.newInstance(new CitrusSpringContextProvider(parentContext));
            try {
                TestContext context = citrus.getCitrusContext().createTestContext();
                var loader = loader(citrus, context, CORE_TEST);
                var testLocalBeanCreations = parentContext.getBean("testLocalBeanCreations", AtomicInteger.class);
                loader.configureTestCase(testCase -> assertThat(testLocalBeanCreations).hasValue(0));

                loader.load();

                assertThat(loader.getTestCase().getTestResult().isSuccess()).isTrue();
                assertThat(context.getVariables())
                        .containsEntry("parentActionRan", "yes")
                        .containsEntry("parentTemplateRan", "yes")
                        .containsEntry("externalTemplateRan", "yes")
                        .containsEntry("conditionalRan", "yes")
                        .containsEntry("parallelRan", "yes")
                        .containsEntry("lastIteration", "2")
                        .containsEntry("waitRan", "yes")
                        .containsEntry("catchRan", "yes")
                        .containsEntry("asyncSuccessRan", "yes")
                        .containsEntry("finallyRan", "yes")
                        .doesNotContainKey("asyncErrorRan");
                assertThat(parentContext.getBean("javaTarget", StringBuilder.class).toString()).isEqualTo("invoked");
                assertThat(testLocalBeanCreations).hasValue(1);

                Server server = parentContext.getBean("testServer", Server.class);
                var serverCalls = inOrder(server);
                serverCalls.verify(server).start();
                serverCalls.verify(server).stop();

                assertThat(context.getReferenceResolver().isResolvable("testLocalBean")).isFalse();
                assertThat(citrus.getCitrusContext().getReferenceResolver().isResolvable("testLocalBean")).isFalse();
            } finally {
                citrus.close();
            }
        }
    }

    @Test
    void shouldFailExpectTimeoutWhenTheSpringEndpointHasAQueuedMessage() {
        try (var parentContext = createParentContext()) {
            parentContext.refresh();

            Citrus citrus = Citrus.newInstance(new CitrusSpringContextProvider(parentContext));
            try {
                TestContext context = citrus.getCitrusContext().createTestContext();
                DirectEndpoint endpoint = parentContext.getBean("parentEndpoint", DirectEndpoint.class);
                endpoint.createProducer().send(new DefaultMessage("Unexpected queued message"), context);

                var loader = loader(citrus, context, "SpringXmlUnexpectedMessageTest")
                        .source("org/citrusframework/spring/xml/" + CORE_TEST + ".xml");
                loader.configureTestCase(testCase -> assertThat(testCase.getActions()).singleElement()
                        .isInstanceOfSatisfying(ReceiveTimeoutAction.class,
                                action -> assertThat(action.getEndpoint()).isSameAs(endpoint)));

                assertThatThrownBy(loader::load)
                        .isInstanceOf(TestCaseFailedException.class)
                        .hasRootCauseMessage("Message timeout validation failed! "
                                + "Received message while waiting for timeout on destination");
                assertThat(loader.getTestCase().getTestResult().isFailed()).isTrue();
            } finally {
                citrus.close();
            }
        }
    }

    @Test
    void shouldRunTheSpringBeanErrorCallbackWhenAnAsyncActionFails() {
        try (var parentContext = createParentContext()) {
            parentContext.refresh();

            Citrus citrus = Citrus.newInstance(new CitrusSpringContextProvider(parentContext));
            try {
                TestContext context = citrus.getCitrusContext().createTestContext();
                context.getTestActionListeners().addTestActionListener(new AbstractTestActionListener() {
                    @Override
                    public void onTestActionFinish(TestCase testCase, TestAction action) {
                        if (action instanceof Async async) {
                            // Keep test finalization from consuming the failure before the callback sees it.
                            waitForCompletion(async, context, 5_000);
                        }
                    }
                });
                var loader = loader(citrus, context, "SpringXmlAsyncErrorTest")
                        .source("org/citrusframework/spring/xml/" + CORE_TEST + ".xml");

                assertThatThrownBy(loader::load)
                        .isInstanceOf(TestCaseFailedException.class)
                        .hasRootCauseMessage("Expected async failure");
                assertThat(loader.getTestCase().getTestResult().isFailed()).isTrue();
                assertThat(context.getVariables()).containsEntry("asyncErrorRan", "yes");
            } finally {
                citrus.close();
            }
        }
    }

    private AnnotationConfigApplicationContext createParentContext() {
        var parentContext = new AnnotationConfigApplicationContext();
        parentContext.register(CitrusSpringConfig.class);
        parentContext.registerBean("parentEndpoint", DirectEndpoint.class,
                () -> new DirectEndpointBuilder().queue(new DefaultMessageQueue("parentQueue")).build());
        parentContext.registerBean("parentActor", TestActor.class, () -> new TestActor("parentActor", true));
        parentContext.registerBean("parentAction", TestAction.class,
                () -> context -> context.setVariable("parentActionRan", "yes"));
        parentContext.registerBean("parentTemplate", Template.class, () -> new Template.Builder()
                .actions((TestAction) context -> context.setVariable("parentTemplateRan", "yes"))
                .build());
        parentContext.registerBean("asyncSuccess", TestAction.class,
                () -> context -> context.setVariable("asyncSuccessRan", "yes"));
        parentContext.registerBean("asyncError", TestAction.class,
                () -> context -> context.setVariable("asyncErrorRan", "yes"));
        parentContext.registerBean("javaTarget", StringBuilder.class, () -> new StringBuilder());
        parentContext.registerBean("testLocalBeanCreations", AtomicInteger.class, () -> new AtomicInteger());
        parentContext.registerBean("testServer", Server.class, () -> mock(Server.class));
        return parentContext;
    }

    private SpringXmlTestLoader loader(Citrus citrus, TestContext context, String testName) {
        var loader = new SpringXmlTestLoader();
        loader.setCitrus(citrus);
        loader.setCitrusContext(citrus.getCitrusContext());
        loader.setContext(context);
        loader.setTestClass(getClass());
        loader.setTestName(testName);
        loader.setPackageName(getClass().getPackageName());
        return loader;
    }
}
