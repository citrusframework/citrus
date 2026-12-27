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

package org.citrusframework.container;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.citrusframework.TestAction;
import org.citrusframework.TestActor;
import org.citrusframework.base.DefaultTestCase;
import org.citrusframework.base.UnitTestSupport;
import org.citrusframework.actions.EchoAction;
import org.citrusframework.actions.FailAction;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.exceptions.TestCaseFailedException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;

import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;

public class TemplateTest extends UnitTestSupport {

    private final TestAction action = Mockito.mock(TestAction.class);

    @Test
    public void testTemplateExecution() {
        reset(action);

        Template template = new Template.Builder()
                .actions(action)
                .build();
        template.execute(context);

        verify(action).execute(context);
    }

    @Test
    public void testTemplateWithParams() {
        context.setVariable("text", "Hello Citrus!");

        EchoAction echo = new EchoAction.Builder().message("${myText}").build();

        Map<String, String> parameters = new HashMap<>();
        parameters.put("param", "Parameter was set");
        parameters.put("myText", "${text}");

        Assertions.assertFalse(context.getVariables().containsKey("param"));
        Assertions.assertFalse(context.getVariables().containsKey("myText"));

        Template template = new Template.Builder()
                .actions(echo)
                .parameters(parameters)
                .build();
        template.execute(context);

        Assertions.assertTrue(context.getVariables().containsKey("param"),
        "Missing new variable 'param' in global test context");
        Assertions.assertEquals("Parameter was set", context.getVariable("param"));

        Assertions.assertTrue(context.getVariables().containsKey("myText"),
                "Missing new variable 'myText' in global test context");
        Assertions.assertEquals("Hello Citrus!", context.getVariable("myText"));
    }

    @Test
    public void testTemplateWithParamsLocalContext() {
        context.setVariable("text", "Hello Citrus!");

        EchoAction echo = new EchoAction.Builder().message("${myText}").build();

        Assertions.assertFalse(context.getVariables().containsKey("myText"));

        Template template = new Template.Builder()
                .actions(echo)
                .parameter("myText", "${text}")
                .globalContext(false)
                .build();
        template.execute(context);

        Assertions.assertFalse(context.getVariables().containsKey("myText"),
                "Variable 'myText' present in global test context, although global context was disabled before");
    }

    @Test
    public void testTemplateMissingParams() {
        context.setVariable("text", "Hello Citrus!");

        EchoAction echo = new EchoAction.Builder().message("${myText}").build();

        Template template = new Template.Builder()
                .actions(echo)
                .build();
        try {
            template.execute(context);
        } catch (CitrusRuntimeException e) {
            return;
        }

        Assertions.fail("Missing CitrusRuntimeException due to unknown parameter");
    }

    @Test
    public void shouldWaitForAsyncActionsWithContextOfTemplate() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch finished = new CountDownLatch(1);
        TestAction blocking = ctx -> {
            try {
                release.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
        // the condition needs a parameter that only exists in the context of the template
        Template template = new Template.Builder()
                .parameter("run", "true")
                .globalContext(false)
                .actions(new Conditional.Builder()
                        .when("${run} = true")
                        .actions(new Async.Builder().actions(blocking).successAction(ctx -> finished.countDown()))
                        .build())
                .build();
        template.execute(context);

        Assertions.assertFalse(template.isDone(context));

        release.countDown();
        Assertions.assertTrue(finished.await(10, TimeUnit.SECONDS));
        long end = System.currentTimeMillis() + 10_000;
        while (!template.isDone(context) && System.currentTimeMillis() < end) {
            Thread.sleep(10);
        }
        Assertions.assertTrue(template.isDone(context));
    }

    @Test
    public void shouldKeepBuilderPropertiesAndFailedAction() {
        TestActor actor = new TestActor();
        FailAction fail = new FailAction.Builder().build();
        Template template = new Template.Builder()
                .templateName("broken")
                .description("Some template")
                .actor(actor)
                .actions(fail)
                .build();

        Assertions.assertEquals("template:broken", template.getName());
        Assertions.assertEquals("Some template", template.getDescription());
        Assertions.assertSame(actor, template.getActor());
        Assertions.assertThrows(CitrusRuntimeException.class, () -> template.execute(context));
        Assertions.assertSame(fail, template.getFailedAction());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    public void shouldFailTestWhenAsyncActionFailsLater(boolean globalContext) {
        CountDownLatch release = new CountDownLatch(1);
        Async async = new Async.Builder()
                .actions(ctx -> {
                    try {
                        release.await(10, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    throw new CitrusRuntimeException("async failure");
                })
                .build();
        // the outer template hands the exception of the nested template on to the test
        Template nested = new Template.Builder().globalContext(globalContext).actions(async).build();
        Template template = new Template.Builder().globalContext(globalContext).actions(nested).build();
        DefaultTestCase test = new DefaultTestCase();
        test.setName("asyncFailure");
        test.addTestAction(template);

        test.execute(context);
        Assertions.assertFalse(template.isDone(context));
        release.countDown();

        TestCaseFailedException failure =
                Assertions.assertThrows(TestCaseFailedException.class, () -> test.finish(context));
        Assertions.assertEquals("async failure", failure.getCause().getMessage());
        Assertions.assertTrue(test.getTestResult().isFailed());
    }

    @ParameterizedTest
    @CsvSource({"true,true", "true,false", "false,true", "false,false"})
    public void shouldRunFinallyActionsOnce(boolean globalContext, boolean failing) {
        AtomicInteger runs = new AtomicInteger();
        TestAction cleanup = ctx -> runs.incrementAndGet();
        TestAction register = ctx -> ctx.doFinally(() -> cleanup);
        TestAction last = failing ? new FailAction.Builder().build() : new EchoAction.Builder().message("ok").build();
        DefaultTestCase test = new DefaultTestCase();
        test.setName("finallyActions");
        test.addTestAction(new Template.Builder().globalContext(globalContext).actions(register, last).build());

        if (failing) {
            Assertions.assertThrows(TestCaseFailedException.class, () -> test.execute(context));
        } else {
            test.execute(context);
        }
        test.finish(context);

        Assertions.assertEquals(1, runs.get());
    }
}
