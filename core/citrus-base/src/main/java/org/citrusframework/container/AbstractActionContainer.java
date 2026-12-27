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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.citrusframework.AbstractTestActionBuilder;
import org.citrusframework.AbstractTestContainerBuilder;
import org.citrusframework.Completable;
import org.citrusframework.TestAction;
import org.citrusframework.TestActionBuilder;
import org.citrusframework.TestActionSourceLocations;
import org.citrusframework.actions.AbstractTestAction;
import org.citrusframework.api.container.TestActionContainer;
import org.citrusframework.context.TestContext;
import org.citrusframework.report.TestActionContainerListener;
import org.citrusframework.report.TestActionListeners;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static java.util.Objects.nonNull;
import static java.util.Optional.ofNullable;

/**
 * Abstract base class for all containers holding several embedded test actions.
 *
 */
public abstract class AbstractActionContainer extends AbstractTestAction implements TestActionContainer, Completable {

    /** Logger */
    private final Logger logger = LoggerFactory.getLogger(getClass());

    /** List of nested actions */
    protected List<TestActionBuilder<?>> actions;

    /** List of all executed actions during container run  */
    private final List<TestAction> executedActions = Collections.synchronizedList(new ArrayList<>());

    /** Last executed action for error reporting reasons */
    private TestAction activeAction;

    /** First nested action that failed during the current execution, if any */
    private final AtomicReference<TestAction> failedAction = new AtomicReference<>();

    protected AbstractActionContainer(String name) {
        this(name, new Sequence.Builder());
    }

    protected AbstractActionContainer(String name, AbstractTestContainerBuilder<?, ?> builder) {
        this(name, builder, builder.getActions());
    }

    /**
     * Constructor for containers that are not built by a container builder.
     */
    protected AbstractActionContainer(String name, AbstractTestActionBuilder<?, ?> builder, List<TestActionBuilder<?>> actions) {
        super(name, builder);
        this.actions = actions;
    }

    /**
     * Runs the give action and makes sure to properly set active and executed action state for this container.
     * @param action
     * @param context
     */
    protected void executeAction(TestAction action, TestContext context) {
        try {
            setActiveAction(action);
            executeNestedAction(action, context);
        } finally {
            setExecutedAction(action);
        }
    }

    /**
     * Runs the given nested action and notifies the {@link TestActionContainerListener}s about its execution.
     * In contrast to {@link #executeAction(TestAction, TestContext)} the active and executed action state of this
     * container is not changed. Containers that are shared across tests (e.g. before/after test sequences) use this
     * method in order to not keep any state between test executions.
     */
    protected void executeNestedAction(TestAction action, TestContext context) {
        if (action.isDisabled(context)) {
            notifyTestActionListeners(context, listeners -> listeners.onNestedActionSkipped(this, action, context));
            action.execute(context);
            return;
        }

        notifyTestActionListeners(context, listeners -> listeners.onNestedActionStart(this, action, context));
        try {
            action.execute(context);
        } catch (RuntimeException | Error e) {
            failedAction.compareAndSet(null, action);
            notifyTestActionListeners(context, listeners -> listeners.onNestedActionFailed(this, action, context, e));
            throw e;
        }
        notifyTestActionListeners(context, listeners -> listeners.onNestedActionSuccess(this, action, context));
    }

    /**
     * Moves exceptions raised by forked actions and finally actions registered on the isolated test context
     * to the calling test context, where the test case picks them up.
     */
    protected static void handBack(TestContext scope, TestContext context) {
        context.getExceptions().addAll(scope.getExceptions());
        scope.getExceptions().clear();
        context.getFinalActions().addAll(scope.getFinalActions());
        scope.getFinalActions().clear();
    }

    void notifyTestActionListeners(TestContext context, Consumer<TestActionListeners> notification) {
        TestActionListeners testActionListeners = context.getTestActionListeners();
        if (nonNull(testActionListeners)) {
            notification.accept(testActionListeners);
        }
    }

    @Override
    public AbstractActionContainer setActions(List<TestAction> actions) {
        this.actions = actions.stream().map(action -> (TestActionBuilder<?>) () -> action).collect(Collectors.toList());
        return this;
    }

    @Override
    public AbstractActionContainer addTestActions(TestAction ... toAdd) {
        actions.addAll((Stream.of(toAdd).map(action -> (TestActionBuilder<?>) () -> action).collect(Collectors.toList())));
        return this;
    }

    public AbstractActionContainer addTestActions(TestActionBuilder<?> ... toAdd) {
        actions.addAll(Arrays.asList(toAdd));
        return this;
    }

    @Override
    public boolean isDone(TestContext context) {
        if (actions.isEmpty() || isDisabled(context)) {
            return true;
        }

        if (activeAction == null && executedActions.isEmpty()) {
            return true;
        }

        if (activeAction != null && !executedActions.contains(activeAction)) {
            if (logger.isDebugEnabled()) {
                logger.debug("{} not completed yet",
                    ofNullable(activeAction.getName()).filter(name -> !name.trim().isEmpty())
                        .orElseGet(() -> activeAction.getClass().getName()));
            }
            return false;
        }

        synchronized (executedActions) {
            Optional<TestAction> pending = executedActions.stream()
                    .filter(Completable.class::isInstance)
                    .filter(action -> !((Completable)action).isDone(context))
                    .findAny();

            if (pending.isPresent()) {
                TestAction action = pending.get();
                if (logger.isInfoEnabled()) {
                    logger.info("{} not completed yet",
                        ofNullable(action.getName()).filter(name -> !name.trim().isEmpty())
                            .orElseGet(() -> action.getClass().getName()));
                }
                return false;
            }
        }

        return true;
    }

    @Override
    public List<TestAction> getActions() {
        return actions.stream().map(actionBuilder -> TestActionSourceLocations.build(actionBuilder)).collect(Collectors.toList());
    }

    @Override
    public long getActionCount() {
        return actions.size();
    }

    @Override
    public AbstractActionContainer addTestAction(TestAction action) {
        actions.add(() -> action);
        return this;
    }

    public AbstractActionContainer addTestAction(TestActionBuilder<?> action) {
        actions.add(action);
        return this;
    }

    @Override
    public int getActionIndex(TestAction action) {
        if (executedActions.contains(action)) {
            return executedActions.indexOf(action);
        }

        if (activeAction != null && activeAction.equals(action)) {
            return executedActions.size();
        }

        return -1;
    }

    @Override
    public TestAction getActiveAction() {
        return activeAction;
    }

    @Override
    public void execute(TestContext context) {
        failedAction.set(null);
        super.execute(context);
    }

    @Override
    public TestAction getFailedAction() {
        return failedAction.get();
    }

    @Override
    public void clearFailedAction() {
        failedAction.set(null);
    }

    @Override
    public void setActiveAction(TestAction action) {
        this.activeAction = action;
    }

    @Override
    public void setExecutedAction(TestAction action) {
        this.executedActions.add(action);
    }

    @Override
    public List<TestAction> getExecutedActions() {
        synchronized (executedActions) {
            return new ArrayList<>(executedActions);
        }
    }

    @Override
    public int getNumberOfExecutedActions() {
        return executedActions.size();
    }

    @Override
    public TestAction getTestAction(int index) {
        if (index < this.executedActions.size()) {
            return this.executedActions.get(index);
        }

        return TestActionSourceLocations.build(actions.get(index));
    }
}
