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

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.citrusframework.TestActionBuilder;
import org.citrusframework.actions.AbstractTestAction;
import org.citrusframework.actions.EchoAction;
import org.citrusframework.actions.SendMessageAction;
import org.citrusframework.context.TestContext;
import org.citrusframework.endpoint.Endpoint;
import org.citrusframework.exceptions.TestCaseFailedException;
import org.citrusframework.spi.SimpleReferenceResolver;
import org.citrusframework.xml.TestActions;
import org.citrusframework.xml.XmlTestCase;
import org.citrusframework.xml.actions.Echo;
import org.citrusframework.xml.actions.Send;
import org.citrusframework.xml.container.Template;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.context.support.StaticApplicationContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class XmlFactoryBeansTest {

    @Test
    void shouldBuildTestCaseWithEagerEndpointAndFinalActions() {
        StaticApplicationContext ctx = new StaticApplicationContext();
        Endpoint ep = Mockito.mock(Endpoint.class);
        ctx.getBeanFactory().registerSingleton("localEp", ep);
        ctx.refresh();

        Send send = new Send();
        send.setEndpoint("localEp");
        Echo finalEcho = new Echo();
        finalEcho.setMessage("done");

        XmlTestCase xmlTestCase = new XmlTestCase();
        xmlTestCase.setName("FactoryTest");
        xmlTestCase.setDescription("desc");
        xmlTestCase.setActions(actionsOf(send));
        xmlTestCase.setFinally(actionsOf(finalEcho));

        XmlTestCaseFactoryBean factory = new XmlTestCaseFactoryBean();
        factory.setXmlTestCase(xmlTestCase);
        factory.setEndpointAwareActions(List.of(send));
        factory.setApplicationContext(ctx);
        factory.afterPropertiesSet();

        SpringXmlTestCase testCase = assertInstanceOf(SpringXmlTestCase.class, factory.getObject());
        assertEquals("FactoryTest", testCase.getName());
        assertEquals("desc", testCase.getDescription());
        assertEquals(1, testCase.getActionCount());
        SendMessageAction builtSend = assertInstanceOf(SendMessageAction.class, testCase.getTestAction(0));
        assertSame(ep, builtSend.getEndpoint());
        assertEquals(1, testCase.getFinalActions().size());
        assertInstanceOf(EchoAction.class, testCase.getFinalActions().get(0));
    }

    @Test
    void shouldBuildTemplateAndStandaloneActionFactoryBeans() {
        StaticApplicationContext ctx = new StaticApplicationContext();
        Endpoint ep = Mockito.mock(Endpoint.class);
        ctx.getBeanFactory().registerSingleton("localEp", ep);
        ctx.refresh();

        Send send = new Send();
        send.setEndpoint("localEp");
        Template xmlTemplate = new Template();
        xmlTemplate.setTemplateName("myTpl");
        xmlTemplate.setActions(actionsOf(send));

        XmlTemplateFactoryBean templateFactory = new XmlTemplateFactoryBean();
        templateFactory.setTemplate(xmlTemplate);
        templateFactory.setEndpointAwareActions(List.of(send));
        templateFactory.setApplicationContext(ctx);
        templateFactory.afterPropertiesSet();

        org.citrusframework.container.Template tpl = templateFactory.getObject();
        assertEquals("myTpl", tpl.getTemplateName());
        assertSame(ep, assertInstanceOf(SendMessageAction.class, tpl.getActions().get(0)).getEndpoint());

        Echo echo = new Echo();
        echo.setMessage("hello");
        XmlTestActionFactoryBean actionFactory = new XmlTestActionFactoryBean();
        actionFactory.setActionBuilder(echo);
        actionFactory.setEndpointAwareActions(List.of());
        actionFactory.setApplicationContext(ctx);
        actionFactory.afterPropertiesSet();

        assertInstanceOf(EchoAction.class, actionFactory.getObject());
    }

    @Test
    void shouldScopeChildContextAcrossExecutionAndFinishAndRestoreOnFailure() {
        StaticApplicationContext childCtx = new StaticApplicationContext();
        childCtx.getBeanFactory().registerSingleton("childOnlyBean", "hello-child");
        childCtx.refresh();

        SimpleReferenceResolver originalResolver = new SimpleReferenceResolver();
        originalResolver.bind("parentOnlyBean", "hello-parent");

        TestContext context = new TestContext();
        context.setReferenceResolver(originalResolver);

        AtomicReference<Object> seenInAction = new AtomicReference<>();
        AtomicReference<Object> seenInFinally = new AtomicReference<>();
        AtomicReference<Object> runtimeBoundSeenInFinally = new AtomicReference<>();

        SpringXmlTestCase testCase = new SpringXmlTestCase(childCtx);
        testCase.setName("ScopedTest");
        testCase.addTestAction(() -> new AbstractTestAction() {
            @Override
            public void doExecute(TestContext ctx) {
                seenInAction.set(ctx.getReferenceResolver().resolve("childOnlyBean"));
                // Review Focus #4: runtime bind stays test-local
                ctx.getReferenceResolver().bind("runtimeLocal", "bound-val");
                throw new RuntimeException("boom");
            }
        });
        testCase.addFinalAction(() -> new AbstractTestAction() {
            @Override
            public void doExecute(TestContext ctx) {
                seenInFinally.set(ctx.getReferenceResolver().resolve("childOnlyBean"));
                runtimeBoundSeenInFinally.set(ctx.getReferenceResolver().resolve("runtimeLocal"));
            }
        });

        // Review Focus #3: restore originalResolver even on exception, and scope finish() too
        assertThrows(TestCaseFailedException.class, () -> testCase.doExecute(context));
        assertSame(originalResolver, context.getReferenceResolver());

        testCase.finish(context);
        assertSame(originalResolver, context.getReferenceResolver());

        assertEquals("hello-child", seenInAction.get());
        assertEquals("hello-child", seenInFinally.get());
        assertEquals("bound-val", runtimeBoundSeenInFinally.get());
        assertFalse(originalResolver.isResolvable("runtimeLocal"));
        assertTrue(originalResolver.isResolvable("parentOnlyBean"));
    }

    private static TestActions actionsOf(TestActionBuilder<?> action) {
        return new TestActions() {
            @Override
            public List<Object> getActions() {
                return List.of(action);
            }
        };
    }
}
