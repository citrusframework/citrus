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
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.citrusframework.AbstractTestContainerBuilder;
import org.citrusframework.TestAction;
import org.citrusframework.TestActionBuilder;
import org.citrusframework.TestActionSourceLocations;
import org.citrusframework.actions.AbstractAsyncTestAction;
import org.citrusframework.api.container.AsyncContainerBuilder;
import org.citrusframework.context.TestContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @since 2.7.4
 */
public class Async extends AbstractActionContainer {

    /** Logger */
    private static final Logger logger = LoggerFactory.getLogger(Async.class);

    private final List<TestActionBuilder<?>> errorActions;
    private final List<TestActionBuilder<?>> successActions;

    public Async(Builder builder) {
        super("async", builder);

        this.successActions = builder.successActions;
        this.errorActions = builder.errorActions;
    }

    @Override
    public void doExecute(TestContext context) {
        logger.debug("Async container forking action execution ...");

        AbstractAsyncTestAction asyncTestAction = new AbstractAsyncTestAction() {
            @Override
            public void doExecuteAsync(TestContext context) {
                for (TestActionBuilder<?> actionBuilder : actions) {
                    executeAction(TestActionSourceLocations.build(actionBuilder), context);
                }
            }

            @Override
            public void onError(TestContext context, Throwable error) {
                logger.debug("Apply error actions after async container ...");
                for (TestActionBuilder<?> actionBuilder : errorActions) {
                    TestAction action = TestActionSourceLocations.build(actionBuilder);
                    action.execute(context);
                }
            }

            @Override
            public void onSuccess(TestContext context) {
                logger.debug("Apply success actions after async container ...");
                for (TestActionBuilder<?> actionBuilder : successActions) {
                    TestAction action = TestActionSourceLocations.build(actionBuilder);
                    action.execute(context);
                }
            }
        };

        executeAction(asyncTestAction, context);
    }

    /**
     * Gets the successActions.
     *
     * @return
     */
    public List<TestAction> getSuccessActions() {
        return successActions.stream().map(TestActionBuilder::build).collect(Collectors.toList());
    }

    /**
     * Gets the errorActions.
     *
     * @return
     */
    public List<TestAction> getErrorActions() {
        return errorActions.stream().map(TestActionBuilder::build).collect(Collectors.toList());
    }

    /**
     * Action builder.
     */
    public static class Builder extends AbstractTestContainerBuilder<Async, Builder>
            implements AsyncContainerBuilder<Async, Builder> {

        private final List<TestActionBuilder<?>> errorActions = new ArrayList<>();
        private final List<TestActionBuilder<?>> successActions = new ArrayList<>();

        public static Builder async() {
            return new Builder();
        }

        @Override
        public Builder errorAction(TestAction action) {
            this.errorActions.add(() -> action);
            return this;
        }

        @Override
        public Builder successAction(TestAction action) {
            this.successActions.add(() -> action);
            return this;
        }

        @Override
        public Builder errorAction(TestActionBuilder<?> action) {
            this.errorActions.add(action);
            return this;
        }

        @Override
        public Builder successAction(TestActionBuilder<?> action) {
            this.successActions.add(action);
            return this;
        }

        @Override
        public Builder errorActions(TestActionBuilder<?>... actions) {
            this.errorActions.addAll(Arrays.asList(actions));
            return this;
        }

        @Override
        public Builder successActions(TestActionBuilder<?>... actions) {
            this.successActions.addAll(Arrays.asList(actions));
            return this;
        }

        @Override
        public Builder errorActions(TestAction... actions) {
            Stream.of(actions).map(action -> (TestActionBuilder<?>) () -> action).forEach(this::errorAction);
            return this;
        }

        @Override
        public Builder successActions(TestAction... actions) {
            Stream.of(actions).map(action -> (TestActionBuilder<?>) () -> action).forEach(this::successAction);
            return this;
        }

        @Override
        public Async build() {
            return doBuild();
        }

        @Override
        protected Async doBuild() {
            return new Async(this);
        }
    }
}
