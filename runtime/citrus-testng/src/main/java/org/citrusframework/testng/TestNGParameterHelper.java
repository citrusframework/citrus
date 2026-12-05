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

package org.citrusframework.testng;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.citrusframework.GherkinTestActionRunner;
import org.citrusframework.TestActionRunner;
import org.citrusframework.TestCase;
import org.citrusframework.TestCaseRunner;
import org.citrusframework.TestParameterAware;
import org.citrusframework.annotations.CitrusResource;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.testng.ITestContext;
import org.testng.ITestResult;
import org.testng.annotations.Parameters;

public final class TestNGParameterHelper {

    /**
     * Prevent instantiation of utility class.
     */
    private TestNGParameterHelper() {
        // prevent instantiation
    }

    /**
     * Resolves method arguments supporting TestNG data provider parameters as well as
     * {@link CitrusResource} annotated methods.
     * @deprecated in favor of {@link #resolveParameter(ITestResult, Method, TestContext)} that reads the
     * data provider parameters from the TestNG test result.
     */
    @Deprecated(since = "5.3.0")
    public static Object[] resolveParameter(Object target, ITestResult testResult, final Method method, TestContext context, int invocationCount) {
        return resolveParameter(testResult, method, context);
    }

    /**
     * Resolves the method arguments of the current test method invocation.
     * <p>
     * Parameters annotated with {@link CitrusResource} get the respective Citrus resource, parameters of type
     * {@link ITestResult} and {@link ITestContext} get the current TestNG test result and context. All other parameters
     * get the values that TestNG has resolved for this invocation, for instance the data provider parameters.
     * TestNG holds these values in the test result, so each invocation receives its own parameters, also when the
     * data provider runs in parallel, and the data provider is not invoked another time.
     *
     * @param testResult the TestNG result of the current test method invocation.
     * @param method the test method.
     * @param context the test context.
     * @return the method arguments.
     */
    public static Object[] resolveParameter(ITestResult testResult, final Method method, TestContext context) {
        Object[] testParameters = Optional.ofNullable(testResult.getParameters()).orElseGet(() -> new Object[0]);

        Object[] values = new Object[method.getParameterTypes().length];
        Class<?>[] parameterTypes = method.getParameterTypes();
        for (int i = 0; i < parameterTypes.length; i++) {
            final Annotation[] parameterAnnotations = method.getParameterAnnotations()[i];
            Class<?> parameterType = parameterTypes[i];
            for (Annotation annotation : parameterAnnotations) {
                if (annotation instanceof CitrusResource) {
                    values[i] = resolveAnnotatedResource(testResult, parameterType, context);
                }
            }

            if (parameterType.equals(ITestResult.class)) {
                values[i] = testResult;
            } else if (parameterType.equals(ITestContext.class)) {
                values[i] = testResult.getTestContext();
            } else if (values[i] == null && i < testParameters.length) {
                values[i] = testParameters[i];
            }
        }

        return values;
    }

    /**
     * Resolves value for annotated method parameter.
     *
     * @param testResult
     * @param parameterType
     * @return
     */
    private static Object resolveAnnotatedResource(ITestResult testResult, Class<?> parameterType, TestContext context) {
        Object storedBuilder = testResult.getAttribute(TestNGHelper.BUILDER_ATTRIBUTE);
        if (TestCaseRunner.class.isAssignableFrom(parameterType)) {
            return storedBuilder;
        } else if (TestActionRunner.class.isAssignableFrom(parameterType)
                && storedBuilder instanceof TestActionRunner) {
            return storedBuilder;
        } else if (GherkinTestActionRunner.class.isAssignableFrom(parameterType)
                && storedBuilder instanceof GherkinTestActionRunner) {
            return storedBuilder;
        } else if (TestContext.class.isAssignableFrom(parameterType)) {
            return context;
        } else {
            throw new CitrusRuntimeException("Not able to provide a Citrus resource injection for type " + parameterType);
        }
    }

    /**
     * Methods adds optional TestNG parameters as variables to the test case.
     *
     * @param method the method currently executed
     * @param testCase the constructed Citrus test.
     */
    public static void injectTestParameters(Method method, TestCase testCase, Object[] parameterValues) {
        if (testCase instanceof TestParameterAware) {
            ((TestParameterAware) testCase).setParameters(getParameterNames(method), parameterValues);
        }
    }

    /**
     * Read parameter names form method annotation.
     * @param method
     * @return
     */
    private static String[] getParameterNames(Method method) {
        String[] parameterNames;
        org.citrusframework.annotations.CitrusParameters citrusParameters =
                method.getAnnotation(org.citrusframework.annotations.CitrusParameters.class);
        CitrusParameters testNgCitrusParameters = method.getAnnotation(CitrusParameters.class);
        Parameters testNgParameters = method.getAnnotation(Parameters.class);
        if (citrusParameters != null) {
            parameterNames = citrusParameters.value();
        } else if (testNgCitrusParameters != null) {
            parameterNames = testNgCitrusParameters.value();
        } else if (testNgParameters != null) {
            parameterNames = testNgParameters.value();
        } else {
            List<String> methodParameterNames = new ArrayList<>();
            for (Parameter parameter : method.getParameters()) {
                methodParameterNames.add(parameter.getName());
            }
            parameterNames = methodParameterNames.toArray(new String[0]);
        }

        return parameterNames;
    }
}
