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

package org.citrusframework.yaml.actions;

import java.util.Arrays;
import java.util.List;

import org.citrusframework.TestCase;
import org.citrusframework.actions.JavaAction;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.yaml.YamlTestLoader;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class JavaTest extends AbstractYamlActionTest {

    @BeforeEach
    public void resetLastInstance() {
        JavaActionTestBean.lastInstance = null;
    }

    @Test
    public void shouldLoadAndExecuteClassAction() {
        context.setVariable("text", "Citrus");
        YamlTestLoader testLoader = createTestLoader("classpath:org/citrusframework/yaml/actions/java-class.citrus.it.yaml");

        testLoader.load();
        TestCase result = testLoader.getTestCase();
        Assertions.assertEquals(1L, result.getActionCount());
        Assertions.assertInstanceOf(JavaAction.class, result.getTestAction(0));

        JavaAction action = (JavaAction) result.getTestAction(0);
        Assertions.assertEquals("Class invocation", action.getDescription());
        Assertions.assertEquals(JavaActionTestBean.class.getName(), action.getClassName());
        Assertions.assertEquals("invoke", action.getMethodName());
        Assertions.assertEquals(Arrays.asList("${text}", 1, 2L, 3D, true), action.getConstructorArgs());

        List<Object> methodArgs = action.getMethodArgs();
        Assertions.assertEquals(6, methodArgs.size());
        Assertions.assertArrayEquals(new String[]{"one", "${text}"}, (String[]) methodArgs.get(0));
        Assertions.assertEquals("${text}", methodArgs.get(1));
        Assertions.assertEquals(4, methodArgs.get(2));
        Assertions.assertEquals(5L, methodArgs.get(3));
        Assertions.assertEquals(6D, methodArgs.get(4));
        Assertions.assertEquals(true, methodArgs.get(5));

        JavaActionTestBean bean = JavaActionTestBean.lastInstance;
        Assertions.assertNotNull(bean);
        Assertions.assertEquals("Citrus", bean.getText());
        Assertions.assertEquals(1, bean.getNumber());
        Assertions.assertEquals(2L, bean.getLongNumber());
        Assertions.assertEquals(3D, bean.getDoubleNumber());
        Assertions.assertTrue(bean.isFlag());
        Assertions.assertArrayEquals(new String[]{"one", "Citrus"}, bean.getInvokedValues());
        Assertions.assertEquals("Citrus", bean.getInvokedText());
        Assertions.assertEquals(4, bean.getInvokedNumber());
        Assertions.assertEquals(5L, bean.getInvokedLongNumber());
        Assertions.assertEquals(6D, bean.getInvokedDoubleNumber());
        Assertions.assertTrue(bean.isInvokedFlag());
    }

    @Test
    public void shouldResolveReference() {
        JavaActionTestBean bean = new JavaActionTestBean();
        context.getReferenceResolver().bind("invocationDummy", bean);
        YamlTestLoader testLoader = createTestLoader("classpath:org/citrusframework/yaml/actions/java-reference.citrus.it.yaml");

        testLoader.load();
        JavaAction action = (JavaAction) testLoader.getTestCase().getTestAction(0);
        Assertions.assertSame(bean, action.getInstance());
        Assertions.assertEquals("Reference invocation", action.getDescription());
        Assertions.assertEquals("hello", bean.getInvokedText());
    }

    @Test
    public void shouldPropagateReferenceResolverToNestedActions() {
        JavaActionTestBean bean = new JavaActionTestBean();
        context.getReferenceResolver().bind("invocationDummy", bean);
        YamlTestLoader testLoader = createTestLoader("classpath:org/citrusframework/yaml/actions/java-nested-reference.citrus.it.yaml");

        testLoader.load();
        Assertions.assertEquals("nested", bean.getInvokedText());
    }

    @Test
    public void shouldNotRepeatArgumentsWhenBuiltAgain() {
        context.setVariable("text", "Citrus");
        YamlTestLoader testLoader = createTestLoader("classpath:org/citrusframework/yaml/actions/java-iterate.citrus.it.yaml");

        testLoader.load();
        Assertions.assertEquals("Citrus", JavaActionTestBean.lastInstance.getText());
        Assertions.assertEquals("run-2", JavaActionTestBean.lastInstance.getInvokedText());
    }

    @Test
    public void shouldFailForUnresolvedReference() {
        YamlTestLoader testLoader = createTestLoader("classpath:org/citrusframework/yaml/actions/java-unresolved-reference.citrus.it.yaml");

        CitrusRuntimeException error = Assertions.assertThrows(CitrusRuntimeException.class, testLoader::load);
        assertMessageInCauseChain(error, "missingDummy");
    }

    @Test
    public void shouldRejectUnsupportedArgumentType() {
        YamlTestLoader testLoader = createTestLoader("classpath:org/citrusframework/yaml/actions/java-unsupported-argument.citrus.it.yaml");

        CitrusRuntimeException error = Assertions.assertThrows(CitrusRuntimeException.class, testLoader::load);
        assertMessageInCauseChain(error, "Found unsupported method argument type");
    }

    @Test
    public void shouldDeferMissingTargetValidationToExecution() {
        YamlTestLoader testLoader = createTestLoader("classpath:org/citrusframework/yaml/actions/java-missing-target.citrus.it.yaml");

        CitrusRuntimeException error = Assertions.assertThrows(CitrusRuntimeException.class, testLoader::load);
        Assertions.assertNotNull(testLoader.getTestCase());
        Assertions.assertInstanceOf(JavaAction.class, testLoader.getTestCase().getTestAction(0));
        assertMessageInCauseChain(error, "Neither class name nor object instance reference is set for Java reflection call");
    }

    private void assertMessageInCauseChain(Throwable error, String message) {
        Throwable current = error;
        while (current != null) {
            if (current.getMessage() != null && current.getMessage().contains(message)) {
                return;
            }
            current = current.getCause();
        }
        Assertions.fail("Expected exception message containing '" + message + "' but got: " + error);
    }
}
