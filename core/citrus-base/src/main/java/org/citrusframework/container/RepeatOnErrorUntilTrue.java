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

import org.citrusframework.AbstractIteratingContainerBuilder;
import org.citrusframework.api.container.IteratingConditionExpression;
import org.citrusframework.api.container.RepeatOnErrorUntilTrueContainerBuilder;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Looping test container iterating the nested test actions in case an error occurred in one
 * of them. Iteration continues until a aborting condition evaluates to true.
 * <p>
 * By default, only a {@link CitrusRuntimeException} causes another iteration. The container can also retry on any exception
 * and on failed Java assertions.
 * <p>
 * Number of iterations is kept in a index variable. The nested test actions can access this variable
 * as normal test variable.
 * <p>
 * Between the iterations container can sleep automatically a given amount of time.
 */
public class RepeatOnErrorUntilTrue extends AbstractIteratingActionContainer {

    private static final Logger logger = LoggerFactory.getLogger(RepeatOnErrorUntilTrue.class);

    private final Duration autoSleep;

    private final boolean retryOnAnyException;

    /**
     * Default constructor.
     */
    public RepeatOnErrorUntilTrue(Builder builder) {
        super("repeat-on-error", builder);

        this.autoSleep = builder.autoSleep;
        this.retryOnAnyException = builder.retryOnAnyException;
    }

    @Override
    public void executeIteration(TestContext context) {
        Throwable failure = null;

        String endReason = "condition";
        while (!checkCondition(context)) {
            try {
                failure = null;
                executeActions(context);
                endReason = "success";
                break;
            } catch (RuntimeException | AssertionError e) {
                if (!retryOnAnyException && !(e instanceof CitrusRuntimeException)) {
                    throw e;
                }

                failure = e;
                endReason = "exhausted";

                logger.info("Caught exception of type {} '{}' - performing retry #{}", e.getClass().getName(), e.getMessage(), index);

                doAutoSleep();
                index++;
            }
        }

        endedBy(endReason);
        if (failure != null) {
            logger.info("All retries failed - raising exception {}", failure.getClass().getName());
            if (failure instanceof AssertionError assertionError) {
                throw assertionError;
            }
            throw (RuntimeException) failure;
        }
    }

    /**
     * Sleep amount of time in between iterations.
     */
    private void doAutoSleep() {
        if (autoSleep.toMillis() > 0) {
            logger.info("Sleeping {}", autoSleep);

            try {
                Thread.sleep(autoSleep.toMillis());
            } catch (InterruptedException e) {
                logger.error("Error during doc generation", e);
                Thread.currentThread().interrupt();
            }

            logger.debug("Returning after {}", autoSleep);
        }
    }

    /**
     * Gets the duration this action sleeps in milliseconds.
     *
     * @return the autoSleep
     * @deprecated use {@link RepeatOnErrorUntilTrue#getAutoSleepDuration()} instead
     */
    @Deprecated(forRemoval = true)
    public Long getAutoSleep() {
        return autoSleep.toMillis();
    }

    /**
     * @return the duration this action sleeps in between retries
     */
    public Duration getAutoSleepDuration() {
        return autoSleep;
    }

    /**
     * @return true when the container retries on any exception and on failed Java assertions, false when it retries on
     * {@link CitrusRuntimeException} only
     */
    public boolean isRetryOnAnyException() {
        return retryOnAnyException;
    }

    /**
     * Action builder.
     */
    public static class Builder extends AbstractIteratingContainerBuilder<RepeatOnErrorUntilTrue, Builder>
            implements RepeatOnErrorUntilTrueContainerBuilder<RepeatOnErrorUntilTrue, Builder> {

        private Duration autoSleep = Duration.ofMillis(1_000L);
        private boolean retryOnAnyException = false;

        public static Builder repeatOnError() {
            return new Builder();
        }

        @Override
        public Builder until(String condition) {
            condition(condition);
            return this;
        }

        @Override
        public Builder until(IteratingConditionExpression condition) {
            condition(condition);
            return this;
        }

        @Deprecated
        @SuppressWarnings("deprecation")
        @Override
        public Builder autoSleep(long autoSleepInMillis) {
            this.autoSleep = Duration.ofMillis(autoSleepInMillis);
            return this;
        }

        @Override
        public Builder autoSleep(Duration autoSleep) {
            this.autoSleep = autoSleep;
            return this;
        }

        @Override
        public Builder retryOnAnyException(boolean enabled) {
            this.retryOnAnyException = enabled;
            return this;
        }

        @Override
        public RepeatOnErrorUntilTrue doBuild() {
            return new RepeatOnErrorUntilTrue(this);
        }
    }
}
