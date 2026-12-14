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

package org.citrusframework.cucumber.xml;

import java.util.Arrays;
import java.util.regex.Pattern;

import jakarta.xml.bind.annotation.XmlAttribute;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlRootElement;
import org.citrusframework.TestActionBuilder;
import org.citrusframework.cucumber.container.StepTemplate;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.ReferenceResolverAware;
import org.citrusframework.xml.TestActions;

/**
 * Plain XML step definition. Builds the step template that CitrusSpringBackend registers as Cucumber glue
 * when it loads a steps file from a Spring application context.
 */
@XmlRootElement(name = "step")
public class Step implements TestActionBuilder<StepTemplate>, ReferenceResolverAware {

    private final StepTemplate.Builder builder = new StepTemplate.Builder();

    private ReferenceResolver referenceResolver;

    private String given;
    private String when;
    private String then;

    @Override
    public StepTemplate build() {
        if (given != null) {
            builder.name("step(given)");
            builder.pattern(Pattern.compile(given));
        } else if (when != null) {
            builder.name("step(when)");
            builder.pattern(Pattern.compile(when));
        } else if (then != null) {
            builder.name("step(then)");
            builder.pattern(Pattern.compile(then));
        }

        builder.setReferenceResolver(referenceResolver);
        builder.getActions().stream()
                .filter(action -> action instanceof ReferenceResolverAware)
                .forEach(action -> ((ReferenceResolverAware) action).setReferenceResolver(referenceResolver));

        return builder.build();
    }

    @XmlAttribute(name = "given")
    public void setGiven(String given) {
        this.given = given;
    }

    @XmlAttribute(name = "when")
    public void setWhen(String when) {
        this.when = when;
    }

    @XmlAttribute(name = "then")
    public void setThen(String then) {
        this.then = then;
    }

    @XmlAttribute(name = "parameter-names")
    public void setParameterNames(String parameterNames) {
        builder.parameterNames(Arrays.asList(parameterNames.split(",")));
    }

    @XmlAttribute(name = "global-context")
    public void setGlobalContext(Boolean globalContext) {
        if (globalContext != null) {
            builder.globalContext(globalContext);
        }
    }

    @XmlElement
    public void setDescription(String description) {
        builder.description(description);
    }

    @XmlElement
    public void setActions(TestActions actions) {
        builder.actions(actions.getActionBuilders().toArray(TestActionBuilder<?>[]::new));
    }

    @Override
    public void setReferenceResolver(ReferenceResolver referenceResolver) {
        this.referenceResolver = referenceResolver;
    }
}
