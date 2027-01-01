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

import org.citrusframework.AbstractSuiteContainerBuilder;
import org.citrusframework.AbstractTestContainerBuilder;
import org.citrusframework.TestAction;
import org.citrusframework.TestActionBuilder;
import org.citrusframework.TestActionSourceLocations;
import org.citrusframework.api.container.AfterSuite;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sequence of Citrus test actions that get executed after a test suite run. Sequence should
 * decide weather to execute according to given suite name and included test groups if any.
 *
 */
public class SequenceAfterSuite extends AbstractSuiteActionContainer implements AfterSuite {

    /** Logger */
    private static final Logger logger = LoggerFactory.getLogger(SequenceAfterSuite.class);

    public SequenceAfterSuite() {
        this(new SequenceAfterSuite.Builder());
    }

    public SequenceAfterSuite(AbstractTestContainerBuilder<?, ?> builder) {
        super("after-suite", builder);
    }

    @Override
    public void doExecute(TestContext context) {
        boolean success = true;

        logger.debug("Entering after suite block");

        if (logger.isDebugEnabled()) {
            logger.debug("Executing {} actions after suite", actions.size());
            logger.debug("");
        }

        for (TestActionBuilder<?> actionBuilder : actions)  {
            TestAction action = TestActionSourceLocations.build(actionBuilder);
            try {
                /* Executing test action and validate its success */
                executeNestedAction(action, context);
            } catch (Exception e) {
                logger.error("After suite action failed {}Nested exception is: ", action.getName(), e);
                logger.error("Continue after suite actions");
                success = false;
            }
        }

        if (!success) {
            throw new CitrusRuntimeException("Error in after suite");
        }
    }

    /**
     * Container builder.
     */
    public static class Builder extends AbstractSuiteContainerBuilder<SequenceAfterSuite, Builder> {

        /**
         * Fluent API action building entry method used in Java DSL.
         * @return
         */
        public static Builder afterSuite() {
            return new Builder();
        }

        @Override
        public SequenceAfterSuite doBuild() {
            return new SequenceAfterSuite(this);
        }
    }
}
