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

import java.io.IOException;

import org.citrusframework.actions.CreateVariablesAction;
import org.citrusframework.actions.EchoAction;
import org.citrusframework.api.container.TestActionContainer;
import org.citrusframework.container.SequenceAfterSuite;
import org.citrusframework.container.SequenceAfterTest;
import org.citrusframework.container.SequenceBeforeSuite;
import org.citrusframework.container.SequenceBeforeTest;
import org.citrusframework.context.TestContext;
import org.citrusframework.context.TestContextFactory;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.support.GenericXmlApplicationContext;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

class SpringXmlLifecycleHooksTest {

    private final TestContextFactory contextFactory = TestContextFactory.newInstance();

    @ParameterizedTest
    @ValueSource(strings = { "", "-5.3.0-SNAPSHOT" })
    void shouldParseAndExecuteXmlActionsInAllLifecycleHooks(String schemaSuffix) throws IOException {
        var fixture = new ClassPathResource("org/citrusframework/spring/xml/lifecycle-hooks-ctx.xml");
        String xml = fixture.getContentAsString(UTF_8)
                .replace("/citrus-config.xsd", "/citrus-config" + schemaSuffix + ".xsd")
                .replace("/citrus-testcase.xsd", "/citrus-testcase" + schemaSuffix + ".xsd");
        try (var applicationContext = new GenericXmlApplicationContext(new ByteArrayResource(xml.getBytes(UTF_8)))) {
            assertHook(applicationContext.getBean("beforeSuite", SequenceBeforeSuite.class), "beforeSuite");
            assertHook(applicationContext.getBean("afterSuite", SequenceAfterSuite.class), "afterSuite");
            assertHook(applicationContext.getBean("beforeTest", SequenceBeforeTest.class), "beforeTest");
            assertHook(applicationContext.getBean("afterTest", SequenceAfterTest.class), "afterTest");
        }
    }

    private void assertHook(TestActionContainer hook, String variable) {
        assertThat(hook.getActions()).satisfiesExactly(
                action -> assertThat(action).isInstanceOf(EchoAction.class),
                action -> assertThat(action).isInstanceOf(CreateVariablesAction.class));

        TestContext context = contextFactory.getObject();
        hook.execute(context);

        assertThat(context.getVariables()).containsEntry(variable, "executed");
    }
}
