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

package org.citrusframework.xml.container;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlRootElement;

import org.citrusframework.TestActionBuilder;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.ReferenceResolverAware;
import org.citrusframework.xml.TestActions;

@XmlRootElement(name = "async")
public class Async implements TestActionBuilder<org.citrusframework.container.Async>, ReferenceResolverAware {

    private final org.citrusframework.container.Async.Builder builder = new org.citrusframework.container.Async.Builder();

    private final List<TestActionBuilder<?>> successActions = new ArrayList<>();
    private final List<TestActionBuilder<?>> errorActions = new ArrayList<>();

    private ReferenceResolver referenceResolver;

    @Override
    public org.citrusframework.container.Async build() {
        Stream.of(builder.getActions(), successActions, errorActions)
                .flatMap(List::stream)
                .filter(action -> action instanceof ReferenceResolverAware)
                .forEach(action -> ((ReferenceResolverAware) action).setReferenceResolver(referenceResolver));

        return builder.build();
    }

    @XmlElement
    public void setDescription(String value) {
        builder.description(value);
    }

    @XmlElement(required = true)
    public void setActions(TestActions actions) {
        builder.actions(actions.getActionBuilders().toArray(TestActionBuilder<?>[]::new));
    }

    @XmlElement
    public void setSuccess(TestActions actions) {
        List<TestActionBuilder<?>> actionBuilders = actions.getActionBuilders();
        successActions.addAll(actionBuilders);
        builder.successActions(actionBuilders.toArray(TestActionBuilder<?>[]::new));
    }

    @XmlElement
    public void setError(TestActions actions) {
        List<TestActionBuilder<?>> actionBuilders = actions.getActionBuilders();
        errorActions.addAll(actionBuilders);
        builder.errorActions(actionBuilders.toArray(TestActionBuilder<?>[]::new));
    }

    @Override
    public void setReferenceResolver(ReferenceResolver referenceResolver) {
        this.referenceResolver = referenceResolver;
    }
}
