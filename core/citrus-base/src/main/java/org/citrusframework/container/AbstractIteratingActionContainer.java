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

import java.time.Duration;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

import org.citrusframework.AbstractIteratingContainerBuilder;
import org.citrusframework.TestActionBuilder;
import org.citrusframework.TestActionSourceLocations;
import org.citrusframework.api.container.IteratingActionContainer;
import org.citrusframework.api.container.IteratingConditionExpression;
import org.citrusframework.base.report.TestActionDetails;
import org.citrusframework.context.TestContext;
import org.citrusframework.context.TestContextFactory;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.exceptions.ValidationException;
import org.citrusframework.util.BooleanExpressionParser;
import org.citrusframework.validation.matcher.ValidationMatcherUtils;

import static java.lang.Thread.currentThread;
import static java.util.Objects.nonNull;
import static java.util.concurrent.Executors.newSingleThreadExecutor;
import static java.util.concurrent.TimeUnit.MILLISECONDS;

public abstract class AbstractIteratingActionContainer extends AbstractActionContainer implements IteratingActionContainer {

    /** The innermost loop that runs in the current thread, which is another thread when the container has a timeout */
    private static final ThreadLocal<Loop> CURRENT_LOOP = new ThreadLocal<>();

    /**
     * Boolean expression string
     */
    protected final String condition;

    /**
     * Optional condition expression evaluates to true or false
     */
    protected final IteratingConditionExpression conditionExpression;

    /**
     * Looping index
     */
    protected int index;

    /**
     * Name of index variable
     */
    protected final String indexName;

    /**
     * Cache start index for further container executions - e.g. in loop
     */
    protected final int start;

    /**
     * Track number of iterations executed.
     */
    private int iterations = 0;

    /**
     * The maximum duration this iteration can take until it reaches a timeout.
     */
    private final Duration timeout;

    protected AbstractIteratingActionContainer(String name, AbstractIteratingContainerBuilder<?, ?> builder) {
        super(name, builder);

        this.condition = builder.getCondition();
        this.conditionExpression = builder.getConditionExpression();
        this.index = builder.getIndex();
        this.indexName = builder.getIndexName();
        this.start = builder.getStart();
        this.timeout = builder.getTimeout();
    }

    @Override
    public final void doExecute(TestContext context) {
        index = start;

        Loop loop = new Loop(CURRENT_LOOP.get());
        TestActionDetails.Recording recording = reportDetails();
        if (conditionExpression == null) {
            recording.add("condition", condition);
        }

        onContainerStart(context);
        notifyTestActionListeners(context, listeners -> listeners.onContainerStart(this, context));
        try {
            if (nonNull(timeout) && timeout.toMillis() > 0) {
                executeIterationWithTimeout(context, loop, recording);
            } else {
                executeLoop(context, loop);
            }
        } catch (RuntimeException | Error e) {
            loop.recordEnd(recording, "error");
            onContainerFailed(context, e);
            notifyTestActionListeners(context, listeners -> listeners.onContainerFailed(this, context, e));
            throw e;
        }
        loop.recordEnd(recording, null);
        onContainerSuccess(context);
        notifyTestActionListeners(context, listeners -> listeners.onContainerSuccess(this, context));
    }

    private void executeLoop(TestContext context, Loop loop) {
        Loop previous = CURRENT_LOOP.get();
        CURRENT_LOOP.set(loop);
        try {
            executeIteration(context);
        } finally {
            if (previous != null) {
                CURRENT_LOOP.set(previous);
            } else {
                CURRENT_LOOP.remove();
            }
        }
    }

    private void executeIterationWithTimeout(TestContext context, Loop loop, TestActionDetails.Recording recording) {
        var executor = newSingleThreadExecutor();

        try {
            var future = executor.submit(() -> executeLoop(context, loop));
            future.get(timeout.toMillis(), MILLISECONDS);
        } catch (ExecutionException | TimeoutException e) {
            if (e instanceof TimeoutException) {
                loop.recordEnd(recording, "timeout");
            } else {
                // the failure of this container always tells about a timeout, so the report names the real cause
                loop.recordEnd(recording, "error");
                recording.add("error", e.getCause());
            }
            throw new CitrusRuntimeException("Iteration reached timeout!", e);
        } catch (InterruptedException e) {
            currentThread().interrupt();
            throw new RuntimeException(e);
        } finally {
            // the caller no longer waits for the loop, so it must not start any more actions
            loop.stop();
            executor.shutdown();
        }
    }

    /**
     * Tells the flow report why the loop has ended, before {@link #executeIteration(TestContext)} returns or fails.
     */
    void endedBy(String reason) {
        Loop loop = CURRENT_LOOP.get();
        if (loop != null) {
            loop.endReason = reason;
        }
    }

    @Override
    public boolean isDone(TestContext context) {
        return super.isDone(context) || !checkCondition(context);
    }

    /**
     * @return the condition
     */
    public String getCondition() {
        return condition;
    }

    /**
     * @return the condition expression
     */
    public IteratingConditionExpression getConditionExpression() {
        return conditionExpression;
    }

    /**
     * @return the index
     */
    public int getIndex() {
        return index;
    }

    /**
     * @return the index name
     */
    public String getIndexName() {
        return indexName;
    }

    /**
     * @return the start index
     */
    public int getStart() {
        return start;
    }

    /**
     * The maximum duration this iteration can take until it reaches a timeout.
     */
    public Duration getTimeout() {
        return timeout;
    }

    /**
     * Execute embedded actions in loop.
     *
     * @param context Test context holding variable information.
     */
    protected abstract void executeIteration(TestContext context);

    /**
     * Executes the nested test actions.
     * @param context Test context holding variable information.
     */
    protected void executeActions(TestContext context) {
        Loop loop = CURRENT_LOOP.get();
        if (loop != null) {
            loop.assertNotStopped();
        }

        iterations++;
        if (loop != null) {
            loop.attempts.incrementAndGet();
        }
        context.setVariable(indexName, String.valueOf(index));

        int iterationIndex = index;
        onIterationStart(iterationIndex, context);
        notifyTestActionListeners(context, listeners -> listeners.onIterationStart(this, iterationIndex, context));
        try {
            for (TestActionBuilder<?> actionBuilder : actions) {
                if (loop != null) {
                    loop.assertNotStopped();
                }
                executeAction(TestActionSourceLocations.build(actionBuilder), context);
            }
        } catch (RuntimeException | Error e) {
            onIterationFailed(iterationIndex, context, e);
            notifyTestActionListeners(context, listeners -> listeners.onIterationFailed(this, iterationIndex, context, e));
            throw e;
        }
        onIterationSuccess(iterationIndex, context);
        notifyTestActionListeners(context, listeners -> listeners.onIterationSuccess(this, iterationIndex, context));
    }

    /**
     * Lifecycle hook invoked when the container starts its execution. No-op by default.
     */
    protected void onContainerStart(TestContext context) {
    }

    /**
     * Lifecycle hook invoked when the container has finished its execution successfully. No-op by default.
     */
    protected void onContainerSuccess(TestContext context) {
    }

    /**
     * Lifecycle hook invoked when the container execution has failed. No-op by default.
     */
    protected void onContainerFailed(TestContext context, Throwable cause) {
    }

    /**
     * Lifecycle hook invoked before the nested actions of an iteration get executed. No-op by default.
     */
    protected void onIterationStart(int iterationIndex, TestContext context) {
    }

    /**
     * Lifecycle hook invoked after all nested actions of an iteration have been executed successfully. No-op by default.
     */
    protected void onIterationSuccess(int iterationIndex, TestContext context) {
    }

    /**
     * Lifecycle hook invoked when one of the nested actions of an iteration has failed. No-op by default.
     */
    protected void onIterationFailed(int iterationIndex, TestContext context, Throwable cause) {
    }

    /**
     * Check aborting condition.
     *
     * @return whether the conditioning has been satisfied.
     */
    protected boolean checkCondition(TestContext context) {
        if (conditionExpression != null) {
            return conditionExpression.evaluate(index, context);
        }

        // replace dynamic content with each iteration
        String conditionString = condition;
        TestContext temp = TestContextFactory.copyOf(context);
        temp.setVariable(indexName, String.valueOf(index));
        conditionString = temp.replaceDynamicContentInString(conditionString);

        if (ValidationMatcherUtils.isValidationMatcherExpression(conditionString)) {
            try {
                ValidationMatcherUtils.resolveValidationMatcher("iteratingCondition", String.valueOf(index), conditionString, context);
                return true;
            } catch (AssertionError | ValidationException e) {
                return false;
            }
        }

        if (conditionString.contains(indexName)) {
            conditionString = conditionString.replaceAll(indexName, String.valueOf(index));
        }

        return BooleanExpressionParser.evaluate(conditionString);
    }

    /**
     * Gets the number of executed iterations.
     */
    public int getIterations() {
        return iterations;
    }

    /**
     * One execution of this container. An action can still run after the timeout, so the end is recorded only once.
     */
    private static final class Loop {

        private final AtomicInteger attempts = new AtomicInteger();
        /** The loop that runs this container as a nested action, or null */
        private final Loop parent;
        private volatile String endReason;
        private volatile boolean stopped;
        private boolean recorded;

        private Loop(Loop parent) {
            this.parent = parent;
        }

        private void stop() {
            stopped = true;
        }

        /**
         * Ends the loop when it or a surrounding loop has been stopped. The exception is not a CitrusRuntimeException,
         * because repeat-on-error would retry after that.
         */
        private void assertNotStopped() {
            for (Loop loop = this; loop != null; loop = loop.parent) {
                if (loop.stopped) {
                    throw new CancellationException("Loop has been stopped after its timeout");
                }
            }
        }

        /**
         * @param defaultReason the reason when the loop did not tell one, or null when it is not known
         */
        private void recordEnd(TestActionDetails.Recording recording, String defaultReason) {
            if (recorded) {
                return;
            }

            recorded = true;
            String reason = endReason;
            recording.add("attempts", attempts.get());
            recording.add("endReason", reason == null || "timeout".equals(defaultReason) ? defaultReason : reason);
        }
    }
}
