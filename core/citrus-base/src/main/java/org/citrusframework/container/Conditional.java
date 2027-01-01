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

import java.util.Objects;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import org.citrusframework.AbstractTestContainerBuilder;
import org.citrusframework.TestActionBuilder;
import org.citrusframework.TestActionSourceLocations;
import org.citrusframework.api.container.ConditionExpression;
import org.citrusframework.api.container.ConditionalContainerBuilder;
import org.citrusframework.base.report.TestActionDetails;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.ValidationException;
import org.citrusframework.log.CitrusLogSettings;
import org.citrusframework.report.ReportMasker;
import org.citrusframework.util.BooleanExpressionParser;
import org.citrusframework.validation.matcher.ValidationMatcherUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Class executes nested test actions if condition expression evaluates to true.
 *
 * @since 1.2
 */
public class Conditional extends AbstractActionContainer {

    /** Logger */
    private static final Logger logger = LoggerFactory.getLogger(Conditional.class);

    /** A variable in the condition */
    private static final Pattern VARIABLE = Pattern.compile("\\$\\{([^{}]+)}");

    /** Boolean condition expression string */
    private final String condition;

    /** Optional condition expression evaluates to true or false */
    private final ConditionExpression conditionExpression;

    /**
     * Default constructor.
     */
    public Conditional(Builder builder) {
        super("conditional", builder);

        this.condition = builder.condition;
        this.conditionExpression = builder.conditionExpression;
    }

    @Override
    public void doExecute(final TestContext context) {
        TestActionDetails.Recording recording = reportDetails();
        if (conditionExpression == null) {
            recording.add("condition", condition);
        }

        boolean conditionMet = checkCondition(context, resolved -> {
            if (!Objects.equals(resolved, condition)) {
                recording.add("condition.resolved", hasSecretVariable(recording.masker()) ? CitrusLogSettings.getLogMaskValue() : resolved);
            }
        });
        recording.add("result", conditionMet);

        if (conditionMet) {
            logger.debug("Condition [ {} ] evaluates to true, executing nested actions", condition);

            for (TestActionBuilder<?> actionBuilder : actions) {
                executeAction(TestActionSourceLocations.build(actionBuilder), context);
            }
        } else {
            logger.debug("Condition [ {} ] evaluates to false, not executing nested actions", condition);
        }
    }

    /**
     * Tells if the condition uses a variable whose name identifies a secret. The resolved condition has the value of
     * the variable but no longer its name, so the report could not mask it later on.
     */
    private boolean hasSecretVariable(ReportMasker masker) {
        return VARIABLE.matcher(condition).results()
                .map(variable -> variable.group(1))
                .anyMatch(name -> !"value".equals(masker.value(name, "value")));
    }

    /**
     * Evaluates condition expression and returns boolean representation.
     * @param context
     * @param resolvedCondition receives the condition with all variables and functions resolved
     * @return
     */
    private boolean checkCondition(TestContext context, Consumer<String> resolvedCondition) {
        if (conditionExpression != null) {
            return conditionExpression.evaluate(context);
        }

        // replace dynamic content with each iteration
        String conditionString = context.replaceDynamicContentInString(condition);
        resolvedCondition.accept(conditionString);
        if (ValidationMatcherUtils.isValidationMatcherExpression(conditionString)) {
            try {
                ValidationMatcherUtils.resolveValidationMatcher("iteratingCondition", "", conditionString, context);
                return true;
            } catch (AssertionError | ValidationException e) {
                return false;
            }
        }

        return BooleanExpressionParser.evaluate(conditionString);
    }

    @Override
    public boolean isDone(TestContext context) {
        return super.isDone(context) || !checkCondition(context, resolved -> { });
    }

    /**
     * Gets the condition expression.
     * @return the expression
     */
    public String getCondition() {
        return this.condition;
    }

    /**
     * Gets the condition expression.
     * @return the conditionExpression
     */
    public ConditionExpression getConditionExpression() {
        return conditionExpression;
    }

    /**
     * Action builder.
     */
    public static class Builder extends AbstractTestContainerBuilder<Conditional, Builder>
            implements ConditionalContainerBuilder<Conditional, Builder> {

        protected String condition;
        private ConditionExpression conditionExpression;

        public static Builder conditional() {
            return new Builder();
        }

        @Override
        public Builder when(String expression) {
            this.condition = expression;
            return this;
        }

        @Override
        public Builder when(ConditionExpression expression) {
            this.conditionExpression = expression;
            return this;
        }

        @Override
        public Conditional doBuild() {
            return new Conditional(this);
        }
    }
}
