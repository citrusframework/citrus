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

package org.citrusframework.actions;

import java.util.List;
import java.util.Optional;

import jakarta.annotation.Nullable;
import org.citrusframework.AbstractTestActionBuilder;
import org.citrusframework.TestAction;
import org.citrusframework.TestActionDetail;
import org.citrusframework.TestActionDetailsAware;
import org.citrusframework.TestActor;
import org.citrusframework.TestActorAware;
import org.citrusframework.TestSourceLocation;
import org.citrusframework.api.common.Described;
import org.citrusframework.api.common.Named;
import org.citrusframework.base.report.TestActionDetails;
import org.citrusframework.context.TestContext;

/**
 * Abstract base class for test actions. Class provides a default name and description.
 */
public abstract class AbstractTestAction implements TestAction, Named, Described, TestActorAware, TestActionDetailsAware {

    /** Describing the test action */
    protected String description;

    /** TestAction name injected as spring bean name */
    private String name = this.getClass().getSimpleName();

    /** This actions explicit test actor */
    private TestActor actor;

    /** Source location within the defining test file, if known */
    private TestSourceLocation sourceLocation;

    /** What the action did, kept for the test report */
    private final TestActionDetails details = new TestActionDetails();

    protected AbstractTestAction() {
        super();
    }

    public AbstractTestAction(String name, AbstractTestActionBuilder<?, ?> builder) {
        this.name = Optional.ofNullable(builder.getName()).orElse(name);
        this.description = builder.getDescription();
        this.actor = builder.getActor();
        this.sourceLocation = builder.getSourceLocation();
    }

    /**
     * Do basic logging and delegate execution to subclass.
     */
    public void execute(TestContext context) {
        if (!isDisabled(context)) {
            details.start(context);
            doExecute(context);
        }
    }

    /**
     * Checks if this test action is disabled. Delegates to test actor defined
     * for this test action by default. Subclasses may add additional disabled logic here.
     *
     * @param context the current test context.
     * @return
     */
    public boolean isDisabled(TestContext context) {
        if (actor != null) {
            return actor.isDisabled();
        } else {
            return false;
        }
    }

    /**
     * Subclasses may add custom execution logic here.
     */
    public abstract void doExecute(TestContext context);

    /**
     * Gets the details of the current execution. Subclasses may add what the test report should tell about the execution.
     * Records nothing in another thread than the one that executes the action.
     */
    protected final TestActionDetails.Recording reportDetails() {
        return details.current();
    }

    @Override
    public List<TestActionDetail> getTestActionDetails() {
        return details.get();
    }

    @Override
    public String getDescription() {
        return description;
    }

    @Override
    public AbstractTestAction setDescription(String description) {
        this.description = description;
        return this;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public @Nullable TestSourceLocation getSourceLocation() {
        return sourceLocation;
    }

    @Override
    public void setSourceLocation(@Nullable TestSourceLocation sourceLocation) {
        this.sourceLocation = sourceLocation;
    }

    public void setName(String name) {
        this.name = name;
    }

    /**
     * Gets the actor.
     * @return the actor to get.
     */
    public TestActor getActor() {
        return actor;
    }

    /**
     * Sets the actor.
     * @param actor the actor to set
     */
    public AbstractTestAction setActor(TestActor actor) {
        this.actor = actor;
        return this;
    }
}
