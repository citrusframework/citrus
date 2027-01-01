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
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.citrusframework.AbstractTestActionBuilder;
import org.citrusframework.TestActionBuilder;
import org.citrusframework.actions.AbstractTestAction;
import org.citrusframework.api.container.WaitContainerBuilder;
import org.citrusframework.api.condition.Condition;
import org.citrusframework.base.report.TestActionDetails;
import org.citrusframework.condition.ActionCondition;
import org.citrusframework.condition.ConditionCheck;
import org.citrusframework.condition.FileCondition;
import org.citrusframework.condition.HttpCondition;
import org.citrusframework.condition.MessageCondition;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static java.util.concurrent.Executors.newSingleThreadExecutor;

/**
 * Pause the test execution until the condition is met or the wait time has been exceeded.
 *
 * @since 2.4
 */
public class Wait extends AbstractTestAction {

    /** Logger */
    private static final Logger logger = LoggerFactory.getLogger(Wait.class);

    /** Condition to be met */
    private final Condition condition;

    /** The total time to wait in milliseconds, for the condition to be met before failing */
    private final String time;

    /** The time interval in milliseconds between each test of the condition */
    private final String interval;

    /**
     * Default constructor.
     */
    public Wait(Builder<?> builder) {
        super("wait", builder);

        this.condition = builder.condition;
        this.time = builder.time;
        this.interval = builder.interval;
    }

    @Override
    public void doExecute(final TestContext context) {
        Progress progress = new Progress(reportDetails());
        progress.recording.add("condition", getConditionKind());

        try {
            waitForCondition(context, progress);
        } finally {
            progress.record();
        }
    }

    private void waitForCondition(TestContext context, Progress progress) {
        Boolean conditionSatisfied = null;
        long timeLeft = getWaitTimeMs(context);
        long intervalMs = getIntervalMs(context);

        if (intervalMs > timeLeft) {
            intervalMs = timeLeft;
        }

        while (timeLeft > 0) {
            timeLeft -= intervalMs;

            logger.debug("Waiting for condition {}", condition.getName());

            ConditionCheck check = progress.next();
            var executor = newSingleThreadExecutor();
            long checkStartTime = System.currentTimeMillis();
            try {
                Future<Boolean> future = executor.submit(() -> check.run(() -> condition.isSatisfied(context)));
                conditionSatisfied = future.get(intervalMs, TimeUnit.MILLISECONDS);
                progress.checked(check, conditionSatisfied);
            } catch (InterruptedException | TimeoutException | ExecutionException e) {
                logger.warn("Condition check interrupted with '{}'", e.getClass().getSimpleName());
                progress.interrupted(check, e, intervalMs);
            } finally {
                executor.shutdownNow();
            }

            if (Boolean.TRUE.equals(conditionSatisfied)) {
                logger.info(condition.getSuccessMessage(context));
                return;
            }

            long sleepTime = intervalMs - (System.currentTimeMillis() - checkStartTime);
            if (sleepTime > 0) {
                try {
                    Thread.sleep(sleepTime);
                } catch (InterruptedException e) {
                    logger.warn("Interrupted during wait!", e);
                }
            }
        }

        throw new CitrusRuntimeException(condition.getErrorMessage(context));
    }

    private String getConditionKind() {
        if (condition instanceof HttpCondition) {
            return "http";
        } else if (condition instanceof FileCondition) {
            return "file";
        } else if (condition instanceof MessageCondition) {
            return "message";
        } else if (condition instanceof ActionCondition) {
            return "action";
        }
        return condition.getName();
    }

    /**
     * Gets total wait time in milliseconds. Either uses second time value or default milliseconds.
     * @param context
     * @return
     */
    private long getWaitTimeMs(TestContext context) {
        return Long.parseLong(context.replaceDynamicContentInString(time));
    }

    /**
     * Gets the time interval for the condition check in milliseconds.
     * @param context
     * @return
     */
    private long getIntervalMs(TestContext context) {
        return Long.parseLong(context.replaceDynamicContentInString(interval));
    }

    public String getTime() {
        return time;
    }

    public Condition getCondition() {
        return condition;
    }

    public String getInterval() {
        return interval;
    }

    /**
     * The checks of one execution. Takes over the state of a check when it ends or when it takes too long, so nothing
     * that such a check does later can change the report.
     */
    private static final class Progress {

        private final TestActionDetails.Recording recording;
        private final long start = System.nanoTime();
        private Map<String, Object> state = Map.of();
        private int attempts;

        private Progress(TestActionDetails.Recording recording) {
            this.recording = recording;
        }

        private ConditionCheck next() {
            attempts++;
            return new ConditionCheck();
        }

        private void checked(ConditionCheck check, boolean satisfied) {
            state = check.getState();
            if (state.keySet().stream().noneMatch(name -> name.startsWith("last"))) {
                state.put("lastState", satisfied ? "satisfied" : "not satisfied");
            }
        }

        private void interrupted(ConditionCheck check, Exception e, long intervalMs) {
            state = check.getState();
            if (e instanceof ExecutionException) {
                state.put("lastError", e.getCause());
            } else if (e instanceof TimeoutException) {
                state.put("lastState", "no result within " + intervalMs + " ms");
            } else {
                state.put("lastState", "interrupted");
            }
        }

        private void record() {
            state.forEach((name, value) -> {
                if (name.equals("url")) {
                    recording.add(name, recording.masker().uri(value.toString()));
                } else {
                    recording.add(name, value);
                }
            });
            recording.add("attempts", attempts);
            recording.add("waitedTime", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) + " ms");
        }
    }

    /**
     * Action builder.
     */
    @SuppressWarnings("unchecked")
    public static class Builder<C extends Condition> extends AbstractTestActionBuilder<Wait, Builder<C>>
            implements TestActionBuilder.DelegatingTestActionBuilder<Wait>, WaitContainerBuilder<Wait, Builder<C>, C> {

        protected C condition;
        protected String time = "5000";
        protected String interval = "1000";

        protected TestActionBuilder<?> delegate;

        public static Builder<Condition> waitFor() {
            return new Builder<>();
        }

        @Override
        public Builder<C> condition(C condition) {
            this.condition = condition;
            this.delegate = this;
            return this;
        }

        @Override
        public ConditionBuilder<Wait, C, ?> condition(ConditionBuilder<Wait, C, ?> conditionBuilder) {
            this.condition = conditionBuilder.getCondition();
            this.delegate = conditionBuilder;
            return conditionBuilder;
        }

        /**
         * The message condition to wait for during execution.
         * @return A WaitMessageConditionBuilder for further configuration
         */
        @Override
        public WaitMessageConditionBuilder message() {
            this.condition = (C) new MessageCondition();
            WaitMessageConditionBuilder builder = new WaitMessageConditionBuilder((Builder<MessageCondition>) this);
            this.delegate = builder;
            return builder;
        }

        /**
         * The test action condition to wait for during execution.
         * @return A WaitActionConditionBuilder for further configuration
         */
        @Override
        public WaitActionConditionBuilder execution() {
            this.condition = (C) new ActionCondition();
            WaitActionConditionBuilder builder = new WaitActionConditionBuilder((Builder<ActionCondition>) this);
            this.delegate = builder;
            return builder;
        }

        /**
         * The HTTP condition to wait for during execution.
         * @return A WaitHttpConditionBuilder for further configuration
         */
        @Override
        public WaitHttpConditionBuilder http() {
            this.condition = (C) new HttpCondition();
            WaitHttpConditionBuilder builder = new WaitHttpConditionBuilder((Builder<HttpCondition>) this);
            this.delegate = builder;
            return builder;
        }

        /**
         * The file condition to wait for during execution.
         * @return A WaitFileConditionBuilder for further configuration
         */
        @Override
        public WaitFileConditionBuilder file() {
            this.condition = (C) new FileCondition();
            WaitFileConditionBuilder builder = new WaitFileConditionBuilder((Builder<FileCondition>) this);
            this.delegate = builder;
            return builder;
        }

        /**
         * The interval in milliseconds to use between each test of the condition
         * @param interval The interval to use
         * @return The altered WaitBuilder
         */
        @Override
        public Builder<C> interval(Long interval) {
            return interval(String.valueOf(interval));
        }

        /**
         * The interval in milliseconds to use between each test of the condition
         * @param interval The interval to use
         * @return The altered WaitBuilder
         */
        @Override
        public Builder<C> interval(String interval) {
            this.interval = interval;
            return this;
        }

        @Override
        public Builder<C> milliseconds(long milliseconds) {
            return milliseconds(String.valueOf(milliseconds));
        }

        @Override
        public Builder<C> milliseconds(String milliseconds) {
            this.time = milliseconds;
            return this;
        }

        @Override
        public Builder<C> seconds(double seconds) {
            milliseconds(Math.round(seconds * 1000));
            return this;
        }

        @Override
        public Builder<C> time(Duration duration) {
            milliseconds(duration.toMillis());
            return this;
        }

        @Override
        public Wait build() {
            return new Wait(this);
        }

        @Override
        public TestActionBuilder<?> getDelegate() {
            return delegate;
        }

        public C getCondition() {
            return (C) condition;
        }
    }
}
