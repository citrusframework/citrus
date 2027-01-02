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

package org.citrusframework.base;

import jakarta.annotation.Nullable;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

import org.citrusframework.CitrusSettings;
import org.citrusframework.TestAction;
import org.citrusframework.TestActionBuilder;
import org.citrusframework.TestActionSourceLocations;
import org.citrusframework.TestCase;
import org.citrusframework.TestCaseMetaInfo;
import org.citrusframework.TestGroupAware;
import org.citrusframework.TestIdentity;
import org.citrusframework.TestIdentityAware;
import org.citrusframework.TestParameterAware;
import org.citrusframework.TestResult;
import org.citrusframework.TestResultInstanceProvider;
import org.citrusframework.TestSourceLocation;
import org.citrusframework.api.container.TestActionContainer;
import org.citrusframework.bean.BeanDefinition;
import org.citrusframework.api.common.InitializingPhase;
import org.citrusframework.container.AbstractActionContainer;
import org.citrusframework.api.container.AfterTest;
import org.citrusframework.api.container.BeforeTest;
import org.citrusframework.base.report.TestFlowReportLocation;
import org.citrusframework.base.report.TestFlowReporter;
import org.citrusframework.context.TestContext;
import org.citrusframework.endpoint.Endpoint;
import org.citrusframework.endpoint.EndpointBuilder;
import org.citrusframework.endpoint.EndpointComponent;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.exceptions.TestCaseFailedException;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.ReferenceResolverAware;
import org.citrusframework.util.ClassLoaderHelper;
import org.citrusframework.util.PropertyUtils;
import org.citrusframework.util.ReflectionHelper;
import org.citrusframework.util.TestUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static java.lang.String.format;
import static java.util.Objects.isNull;
import static java.util.Objects.nonNull;
import static org.citrusframework.TestResult.failed;
import static org.citrusframework.TestResult.skipped;
import static org.citrusframework.TestResult.success;
import static org.citrusframework.util.TestUtils.waitForCompletion;

/**
 * Default test case implementation holding a list of test actions to execute. Test case also holds variable definitions and
 * performs the test lifecycle such as start, finish, before and after test.
 *
 */
public class DefaultTestCase extends AbstractActionContainer implements TestCase, TestGroupAware, TestParameterAware, TestIdentityAware {

    private static final Logger logger = LoggerFactory.getLogger(DefaultTestCase.class);

    private static final TestResultInstanceProvider DEFAULT_TEST_RESULT_INSTANCE_PROVIDER = new DefaultTestResultInstanceProvider();

    /**
     * Further chain of test actions to be executed in any case (success, error)
     * Usually used to clean up database in any case of test result
     */
    private List<TestActionBuilder<?>> finalActions = new ArrayList<>();

    /**
     * Tests variables
     */
    private Map<String, Object> variableDefinitions = new LinkedHashMap<>();

    /**
     * Adhoc endpoint definitions that create endpoints as part of the test.
     */
    private final List<String> endpointDefinitions = new ArrayList<>();

    /**
     * Adhoc endpoints that are port of the test.
     */
    private final List<EndpointBuilder<?>> endpoints = new ArrayList<>();

    /**
     * Adhoc bean definitions that are part of the test configuration.
     */
    private final List<BeanDefinition> beanDefinitions = new ArrayList<>();

    /**
     * Meta-Info
     */
    private TestCaseMetaInfo metaInfo = new TestCaseMetaInfo();

    /**
     * Test class type
     */
    private Class<?> testClass = this.getClass();

    /**
     * Test package name
     */
    private String packageName = this.getClass().getPackage().getName();

    /**
     * In case test was called with parameters from outside
     */
    private final Map<String, Object> parameters = new LinkedHashMap<>();

    /**
     * Identity of this test case in the test engine, null if not known
     */
    private TestIdentity testIdentity;

    /**
     * The result of this test case
     */
    private TestResult testResult;

    /**
     * Source location of the first failed finally action, if any
     */
    private TestSourceLocation failedFinalActionLocation;

    /**
     * Marks this test case as instance that grows in size step by step as test actions are executed
     */
    private boolean incremental = false;

    /**
     * Test groups
     */
    private String[] groups;

    /**
     * Time to wait for nested actions to finish
     */
    private long timeout = 10000L;

    /** Time when the test started. The duration is measured apart from it, so a change of the system clock does not matter. */
    private volatile Instant startTime;
    private final AtomicLong startTimeNanos = new AtomicLong(0L);
    private final AtomicLong stopTimeNanos = new AtomicLong(0L);

    public DefaultTestCase() {
        super("test");
    }

    @Override
    public void doExecute(final TestContext context) {
        if (!getMetaInfo().getStatus().equals(TestCaseMetaInfo.Status.DISABLED)) {
            try {
                start(context);

                executeTest(context);

                testResult = getTestResultInstanceProvider(context).createSuccess(this);
            } catch (final TestCaseFailedException e) {
                gracefullyStopTimer();
                throw e;
            } catch (final Exception | Error e) {
                testResult = getTestResultInstanceProvider(context).createFailed(this, e);
                throw new TestCaseFailedException(e);
            }
        } else {
            startTime = null;
            testResult = getTestResultInstanceProvider(context).createSkipped(this);
            addTestResultDetails(context);
            context.getTestListeners().onTestSkipped(this);
        }
    }

    private void executeTest(TestContext context) {
        context.getTestListeners().onTestExecutionStart(this);
        for (final TestActionBuilder<?> actionBuilder : actions) {
            executeAction(TestActionSourceLocations.build(actionBuilder), context);
        }
    }

    @Override
    public void start(final TestContext context) {
        startTime = Instant.now();
        context.getTestListeners().onTestStart(this, context);

        try {
            logger.debug("Initializing test case");

            traceVariables("Global", context);
            initializeTestParameters(parameters, context);
            initializeTestVariables(variableDefinitions, context);
            traceVariables("Test", context);
            initializeBeans(beanDefinitions, context);
            initializeEndpoints(endpoints, endpointDefinitions, context);

            beforeTest(context);
        } catch (final Exception | Error e) {
            testResult = getTestResultInstanceProvider(context).createFailed(this, e);
            throw new TestCaseFailedException(e);
        }
    }

    @Override
    public void beforeTest(final TestContext context) {
        restartTimer();

        if (context.getBeforeTest().isEmpty()) {
            return;
        }

        try {
            context.getTestListeners().onBeforeTestStart(this);
            doExecuteSequenceBefore(context);
        } finally {
            context.getTestListeners().onBeforeTestEnd(this);
        }
    }

    private void doExecuteSequenceBefore(TestContext context) {
        for (final BeforeTest sequenceBeforeTest : context.getBeforeTest()) {
            try {
                if (sequenceBeforeTest.shouldExecute(getName(), packageName, groups)) {
                    sequenceBeforeTest.execute(context);
                }
            } catch (final Exception e) {
                throw new CitrusRuntimeException("Before test failed with errors", e);
            }
        }
    }

    @Override
    public void afterTest(final TestContext context) {
        if (context.getAfterTest().isEmpty()) {
            return;
        }

        try {
            context.getTestListeners().onAfterTestStart(this);
        } finally {
            doExecuteSequenceAfter(context);
            context.getTestListeners().onAfterTestEnd(this);
        }
    }

    private void doExecuteSequenceAfter(TestContext context) {
        for (final AfterTest sequenceAfterTest : context.getAfterTest()) {
            try {
                if (sequenceAfterTest.shouldExecute(getName(), packageName, groups)) {
                    sequenceAfterTest.execute(context);
                }
            } catch (final Exception | Error e) {
                logger.warn("After test failed with errors", e);
            }
        }
    }

    @Override
    public void executeAction(final TestAction action, final TestContext context) {
        if (context.hasExceptions()) {
            throw context.getExceptions().remove(0);
        }

        try {
            setActiveAction(action);

            if (!action.isDisabled(context)) {
                context.getTestActionListeners().onTestActionStart(this, action);
                action.execute(context);
                context.getTestActionListeners().onTestActionFinish(this, action);
            } else {
                context.getTestActionListeners().onTestActionSkipped(this, action);
            }
        } catch (final Exception | Error e) {
            testResult = getTestResultInstanceProvider(context).createFailed(this, e);
            TestSourceLocation sourceLocation = resolveSourceLocation(action);
            if (sourceLocation != null) {
                testResult.withSourceLocation(sourceLocation);
            }
            context.getTestActionListeners().onTestActionFailed(this, action, e);
            throw new TestCaseFailedException(e);
        } finally {
            setExecutedAction(action);
        }
    }

    /**
     * Resolves the source location of the failed action. Descends only into nested actions that are
     * known to have thrown, so the innermost failing action wins. If the innermost action has no
     * location, outward actions are consulted as fallback.
     */
    public static @Nullable TestSourceLocation resolveSourceLocation(final TestAction action) {
        List<TestAction> chain = new ArrayList<>();
        Set<TestAction> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        TestAction current = action;
        while (current != null && seen.add(current)) {
            chain.add(current);
            TestAction nested = null;
            if (current instanceof TestActionContainer container) {
                nested = container.getFailedAction();
            }
            if (nested == null || nested == current) {
                break;
            }
            current = nested;
        }
        for (int i = chain.size() - 1; i >= 0; i--) {
            TestSourceLocation location = chain.get(i).getSourceLocation();
            if (location != null) {
                return location;
            }
        }
        return null;
    }

    /**
     * Attaches the location of the first failed finally action to the test result, unless the
     * result already carries a location.
     */
    private void attachFailedFinalLocation() {
        if (testResult != null && testResult.getSourceLocation() == null && failedFinalActionLocation != null) {
            testResult.withSourceLocation(failedFinalActionLocation);
        }
    }

    /**
     * Adds the start time, the failure details and the test parameters to the test result. The parameters of a custom result provider
     * are left to that provider.
     */
    private void addTestResultDetails(TestContext context) {
        if (testResult == null) {
            return;
        }

        if (startTime != null) {
            testResult.withStartTime(startTime);
        }

        TestResultDetails details = new TestResultDetails(context.getLogModifier());
        details.addFailureDetails(testResult);
        if (getTestResultInstanceProvider(context) == DEFAULT_TEST_RESULT_INSTANCE_PROVIDER) {
            details.addParameters(testResult, parameters);
        }
    }

    @Override
    public void fail(Throwable throwable) {
        Instant failureStartTime = startTime != null ? startTime : Instant.now();
        setTestResult(failed(getName(), testClass.getName(), throwable).withStartTime(failureStartTime));
        completeTestResultWithDuration();
    }

    /**
     * Fails a test case that is not going to be finished, so its result gets the failure details and the test
     * parameters right away.
     */
    public void fail(Throwable throwable, TestContext context) {
        fail(throwable);
        addTestResultDetails(context);
    }

    /**
     * Method that will be executed in any case of test case result (success, error). Usually used for clean up tasks.
     */
    public void finish(final TestContext context) {
        if (getMetaInfo().getStatus().equals(TestCaseMetaInfo.Status.DISABLED)) {
            return;
        }

        try {
            CitrusRuntimeException contextException = null;
            if (isNull(testResult)) {
                if (context.hasExceptions()) {
                    contextException = context.getExceptions().remove(0);
                    testResult = getTestResultInstanceProvider(context).createFailed(this, contextException);
                } else {
                    testResult = getTestResultInstanceProvider(context).createSuccess(this);
                }
            }

            if (context.isSuccess(testResult)) {
                waitForCompletion(this, context, timeout);
            }

            executeFinalActions(context);

            if (context.hasExceptions()) {
                if (contextException != null || (testResult != null && testResult.isFailed())) {
                    // Test already failed — attach final action errors as suppressed
                    Throwable originalCause = contextException != null ? contextException : testResult.getCause();
                    if (originalCause != null) {
                        context.getExceptions().forEach(originalCause::addSuppressed);
                    }
                    context.getExceptions().clear();
                } else {
                    contextException = context.getExceptions().remove(0);
                    testResult = getTestResultInstanceProvider(context).createFailed(this, contextException);
                }
            }

            if (contextException != null) {
                throw new TestCaseFailedException(contextException);
            }
        } catch (final TestCaseFailedException e) {
            if (isNull(testResult) || testResult.isSuccess()) {
                testResult = getTestResultInstanceProvider(context).createFailed(this, e.getCause());
            }
            throw e;
        } catch (final Exception | Error e) {
            testResult = getTestResultInstanceProvider(context).createFailed(this, e);
            throw new TestCaseFailedException(e);
        } finally {
            attachFailedFinalLocation();
            addTestResultDetails(context);
            context.getTestListeners().onTestExecutionEnd(this);
            doFinishTest(context);
        }
    }

    private void doFinishTest(TestContext context) {
        try {
            if (testResult != null) {
                if (testResult.isSuccess()) {
                    context.getTestListeners().onTestSuccess(this);
                } else {
                    attachFlowReportLocation(context);
                    context.getTestListeners().onTestFailure(this, testResult.getCause());
                }
            }

            afterTest(context);
        } finally {
            completeTestResultWithDuration();
            context.getTestListeners().onTestFinalization(this);
        }
    }

    /**
     * Attach the location of the flow report to the failure of this test, so the test engine prints it with the failure.
     */
    private void attachFlowReportLocation(TestContext context) {
        if (!testResult.isFailed() || testResult.getCause() == null) {
            return;
        }

        Throwable cause = testResult.getCause();
        context.getTestListeners().getTestListeners().stream()
                .filter(TestFlowReporter.class::isInstance)
                .map(TestFlowReporter.class::cast)
                .findFirst()
                .ifPresent(reporter -> TestFlowReportLocation.reportPath(getName(), reporter.getReportDirectory())
                        .ifPresent(path -> {
                            String message = TestFlowReportLocation.message(path);
                            if (!hasSuppressed(cause, message)) {
                                try {
                                    cause.addSuppressed(new CitrusRuntimeException(message));
                                } catch (RuntimeException e) {
                                    logger.debug("Unable to attach the flow report location to the test failure", e);
                                }
                            }
                        }));
    }

    private static boolean hasSuppressed(Throwable cause, String message) {
        Throwable[] suppressed = cause.getSuppressed();
        return suppressed != null && Arrays.stream(suppressed).anyMatch(exception -> message.equals(exception.getMessage()));
    }

    private void restartTimer() {
        startTimeNanos.set(System.nanoTime());
        stopTimeNanos.set(0);
    }

    private void completeTestResultWithDuration() {
        gracefullyStopTimer();

        if (nonNull(testResult)) {
            testResult.withDuration(Duration.ofNanos(getTestDuration()));
        }
    }

    private long getTestDuration() {
        if (startTimeNanos.get() == 0) {
            return 0;
        } else if (stopTimeNanos.get() == 0) {
            return System.nanoTime() - startTimeNanos.get();
        } else {
            return stopTimeNanos.get() - startTimeNanos.get();
        }
    }

    private void gracefullyStopTimer() {
        stopTimeNanos.compareAndSet(0L, System.nanoTime());
    }

    /**
     * Run final test actions.
     */
    private void executeFinalActions(TestContext context) {
        if (finalActions.isEmpty() && context.getFinalActions().isEmpty()) {
            return;
        }

        try {
            context.getTestListeners().onFinalActionsStart(this);
            doExecuteFinalActions(context);
        } finally {
            context.getTestListeners().onFinalActionsEnd(this);
        }
    }

    private void doExecuteFinalActions(TestContext context) {
        logger.debug("Entering finally block in test case");

        /* walk through the finally-chain and execute the actions in there */
        for (final TestActionBuilder<?> actionBuilder : finalActions) {
            TestAction action = TestActionSourceLocations.build(actionBuilder);
            try {
                if (!action.isDisabled(context)) {
                    context.getTestActionListeners().onTestActionStart(this, action);
                    action.execute(context);
                    context.getTestActionListeners().onTestActionFinish(this, action);
                } else {
                    context.getTestActionListeners().onTestActionSkipped(this, action);
                }
            } catch (final Exception | Error e) {
                if (failedFinalActionLocation == null) {
                    failedFinalActionLocation = resolveSourceLocation(action);
                }
                context.addException(new CitrusRuntimeException("Failed to execute final test actions", e));
                context.getTestActionListeners().onTestActionFailed(this, action, e);
            }
        }

        /* test context may also have some actions to run finally: the last registered cleanup
         * runs first, so a service stops while the things that depend on it are still up */
        final List<TestActionBuilder<?>> contextFinalActions = context.getFinalActions();
        for (int i = contextFinalActions.size() - 1; i >= 0; i--) {
            TestAction action = TestActionSourceLocations.build(contextFinalActions.get(i));
            try {
                if (!action.isDisabled(context)) {
                    context.getTestActionListeners().onTestActionStart(this, action);
                    action.execute(context);
                    context.getTestActionListeners().onTestActionFinish(this, action);
                } else {
                    context.getTestActionListeners().onTestActionSkipped(this, action);
                }
            } catch (final Exception | Error e) {
                if (failedFinalActionLocation == null) {
                    failedFinalActionLocation = resolveSourceLocation(action);
                }
                context.addException(new CitrusRuntimeException("Failed to execute final test actions", e));
                context.getTestActionListeners().onTestActionFailed(this, action, e);
            }
        }
    }

    /**
     * Print variables in given test context.
     */
    private void traceVariables(String scope, TestContext context) {
        if (context.hasVariables() && logger.isTraceEnabled()) {
            logger.trace("{} variables:", scope);
            for (final Map.Entry<String, Object> entry : context.getVariables().entrySet()) {
                logger.trace("{} = {}", entry.getKey(), entry.getValue());
            }
        }
    }

    /**
     * Sets test parameters as test variables.
     */
    private void initializeTestParameters(Map<String, Object> parameters, TestContext context) {
        // add default variables for test
        context.setVariable(CitrusSettings.getTestNameVariable(), getName());
        context.setVariable(CitrusSettings.getTestIdVariable(), TestUtils.getTestId(this));
        context.setVariable(CitrusSettings.getTestPackageVariable(), packageName);

        for (final Map.Entry<String, Object> paramEntry : parameters.entrySet()) {
            logger.debug("Initializing test parameter '{}' as variable", paramEntry.getKey());
            context.setVariable(paramEntry.getKey(), paramEntry.getValue());
        }
    }

    /**
     * Initialize the test variables in the given test context.
     */
    private void initializeTestVariables(Map<String, Object> variableDefinitions, TestContext context) {
        /* build up the global test variables in TestContext by
         * getting the names and the current values of all variables */
        for (final Map.Entry<String, Object> entry : variableDefinitions.entrySet()) {
            final String key = entry.getKey();
            final Object value = entry.getValue();

            if (value instanceof String) {
                //check if value is a variable or function (and resolve it accordingly)
                context.setVariable(key, context.replaceDynamicContentInString(value.toString()));
            } else {
                context.setVariable(key, value);
            }
        }
    }

    /**
     * Initialize endpoints with given uris in the test context.
     */
    private void initializeEndpoints(List<EndpointBuilder<?>> endpointBuilder, List<String> endpointUris, TestContext context) {
        List<Endpoint> bindToRegistry = new ArrayList<>();

        /* use given endpoint uris to create endpoints adhoc with the current test context */
        for (final EndpointBuilder<?> builder : endpointBuilder) {
            if (builder instanceof ReferenceResolverAware resolverAware) {
                resolverAware.setReferenceResolver(context.getReferenceResolver());
            }

            Endpoint endpoint = builder.build();
            if (endpoint instanceof ReferenceResolverAware resolverAware) {
                resolverAware.setReferenceResolver(context.getReferenceResolver());
            }

            bindToRegistry.add(endpoint);
        }

        /* use given endpoint uris to create endpoints adhoc with the current test context */
        for (final String endpointUri : endpointUris) {
            logger.debug("Initializing endpoint '{}'", endpointUri);
            Endpoint endpoint = context.getEndpointFactory().create(endpointUri, context);

            if (endpointUri.contains(EndpointComponent.ENDPOINT_NAME + "=")) {
                bindToRegistry.add(endpoint);
            }
        }

        for (final Endpoint endpoint : bindToRegistry) {
            if (context.getReferenceResolver().isResolvable(endpoint.getName())) {
                logger.warn("Skip binding endpoint to bean registry, because endpoint already exists: {}", endpoint.getName());
            } else {
                logger.info("Binding endpoint {} to bean registry", endpoint.getName());
                context.getReferenceResolver().bind(endpoint.getName(), endpoint);

                if (endpoint instanceof InitializingPhase initializingEndpoint) {
                    initializingEndpoint.initialize(context);
                }

                endpoint.exposeConnectionSettings(context);
            }
        }
    }

    /**
     * Initialize beans with given definitions in the test context.
     */
    private void initializeBeans(List<BeanDefinition> beanDefinitions, TestContext context) {
        for (final BeanDefinition beanDef : beanDefinitions) {
            logger.debug("Initializing bean '{}' of type '{}'", beanDef.getName(), beanDef.getType());
            try {
                Class<?> clazz = Class.forName(beanDef.getType(), true, ClassLoaderHelper.getContextClassLoader());
                Object bean = ClassLoaderHelper.instantiateType(clazz);

                for (Map.Entry<String, String> property : beanDef.getProperties().entrySet()) {
                    String setterName = "set" + property.getKey().substring(0, 1).toUpperCase() + property.getKey().substring(1);
                    ReflectionHelper.doWithMethods(clazz, method -> {
                        if (method.getName().equals(setterName) && method.getParameterTypes().length == 1) {
                            Object convertedValue = context.getTypeConverter()
                                    .convertIfNecessary(property.getValue(), method.getParameterTypes()[0]);
                            ReflectionHelper.invokeMethod(method, bean, convertedValue);
                        }
                    });
                }

                if (bean instanceof ReferenceResolverAware resolverAware) {
                    resolverAware.setReferenceResolver(context.getReferenceResolver());
                }

                PropertyUtils.configure(beanDef.getName(), bean, context.getReferenceResolver());

                if (bean instanceof InitializingPhase initializingBean) {
                    initializingBean.initialize();
                }

                if (context.getReferenceResolver().isResolvable(beanDef.getName())) {
                    logger.warn("Skip binding bean to registry, because bean already exists: {}", beanDef.getName());
                } else {
                    logger.info("Binding bean {} to bean registry", beanDef.getName());
                    context.getReferenceResolver().bind(beanDef.getName(), bean);
                }
            } catch (ClassNotFoundException e) {
                throw new CitrusRuntimeException(
                        "Failed to instantiate bean '%s' - class '%s' not found".formatted(beanDef.getName(), beanDef.getType()), e);
            } catch (Exception e) {
                throw new CitrusRuntimeException(
                        "Failed to instantiate bean '%s' of type '%s'".formatted(beanDef.getName(), beanDef.getType()), e);
            }
        }
    }

    /**
     * Setter for variables.
     */
    public void setVariableDefinitions(final Map<String, Object> variableDefinitions) {
        this.variableDefinitions = variableDefinitions;
    }

    @Override
    public Map<String, Object> getVariableDefinitions() {
        return variableDefinitions;
    }

    @Override
    public List<String> getEndpointDefinitions() {
        return endpointDefinitions;
    }

    @Override
    public List<EndpointBuilder<?>> getEndpoints() {
        return endpoints;
    }

    public List<BeanDefinition> getBeanDefinitions() {
        return beanDefinitions;
    }

    /**
     * Setter for finally chain.
     */
    public void setFinalActions(final List<TestAction> finalActions) {
        this.finalActions = finalActions.stream().map(action -> (TestActionBuilder<?>) () -> action).collect(Collectors.toList());
    }

    private TestResultInstanceProvider getTestResultInstanceProvider(TestContext context) {

        ReferenceResolver referenceResolver = context.getReferenceResolver();
        if (referenceResolver != null && referenceResolver.isResolvable(TestResultInstanceProvider.class)) {
            return referenceResolver.resolve(TestResultInstanceProvider.class);
        }

        return DEFAULT_TEST_RESULT_INSTANCE_PROVIDER;
    }

    @Override
    public String toString() {
        final StringBuilder stringBuilder = new StringBuilder();

        stringBuilder.append("[testVariables:");

        for (final Map.Entry<String, Object> entry : variableDefinitions.entrySet()) {
            stringBuilder.append(entry.getKey()).append("=").append(entry.getValue().toString()).append(";");
        }

        stringBuilder.append("] ");

        stringBuilder.append("[testActions:");

        for (final TestActionBuilder<?> actionBuilder : actions) {
            TestAction action = TestActionSourceLocations.build(actionBuilder);
            stringBuilder.append(action.getClass().getName()).append(";");
        }

        stringBuilder.append("] ");

        return super.toString() + stringBuilder;
    }

    @Override
    public void addFinalAction(final TestActionBuilder<?> testAction) {
        this.finalActions.add(testAction);
    }

    @Override
    public TestCaseMetaInfo getMetaInfo() {
        return metaInfo;
    }

    /**
     * Set the test case meta information.
     *
     * @param metaInfo the metaInfo to set
     */
    public void setMetaInfo(final TestCaseMetaInfo metaInfo) {
        this.metaInfo = metaInfo;
    }

    /**
     * Get all actions in the finally chain.
     *
     * @return the finalActions
     */
    public List<TestAction> getFinalActions() {
        return finalActions.stream().map(TestActionBuilder::build).collect(Collectors.toList());
    }

    @Override
    public void setPackageName(final String packageName) {
        this.packageName = packageName;
    }

    @Override
    public String getPackageName() {
        return packageName;
    }

    @Override
    public void setTestClass(final Class<?> type) {
        this.testClass = type;
    }

    @Override
    public Class<?> getTestClass() {
        return testClass;
    }

    @Override
    public void setTestIdentity(@Nullable TestIdentity testIdentity) {
        this.testIdentity = testIdentity;
    }

    @Override
    public @Nullable TestIdentity getTestIdentity() {
        return testIdentity;
    }

    @Override
    public void setParameters(final String[] parameterNames, final Object[] parameterValues) {
        if (parameterNames.length != parameterValues.length) {
            throw new CitrusRuntimeException(
                    format(
                            "Invalid test parameter usage - received '%s' parameters with '%s' values",
                            parameterNames.length,
                            parameterValues.length));
        }

        for (int i = 0; i < parameterNames.length; i++) {
            if (parameterValues[i] != null) {
                this.parameters.put(parameterNames[i], parameterValues[i]);
            }
        }
    }

    @Override
    public List<TestActionBuilder<?>> getActionBuilders() {
        return actions;
    }

    @Override
    public List<TestActionBuilder<?>> getFinalActionBuilders() {
        return finalActions;
    }

    @Override
    public Map<String, Object> getParameters() {
        return parameters;
    }

    @Override
    public void setIncremental(boolean incremental) {
        this.incremental = incremental;
    }

    @Override
    public boolean isIncremental() {
        return incremental;
    }

    @Override
    public void setTestResult(final TestResult testResult) {
        this.testResult = testResult;
    }

    @Override
    public TestResult getTestResult() {
        return testResult;
    }

    @Override
    public String[] getGroups() {
        return groups;
    }

    @Override
    public void setGroups(final String[] groups) {
        this.groups = groups;
    }

    /**
     * Sets the timeout.
     */
    public void setTimeout(final long timeout) {
        this.timeout = timeout;
    }

    /**
     * Gets the timeout.
     */
    public long getTimeout() {
        return timeout;
    }

    /**
     * Default implementation of {@link TestResultInstanceProvider} that provides simple TestResults.
     * The test case adds its parameters when the result is complete.
     */
    private static final class DefaultTestResultInstanceProvider implements TestResultInstanceProvider {

        @Override
        public TestResult createSuccess(TestCase testCase) {
            return success(testCase.getName(), testCase.getTestClass().getName());
        }

        @Override
        public TestResult createFailed(TestCase testCase, Throwable throwable) {
            return failed(testCase.getName(), testCase.getTestClass().getName(), throwable);
        }

        @Override
        public TestResult createSkipped(TestCase testCase) {
            return skipped(testCase.getName(), testCase.getTestClass().getName());
        }
    }
}
