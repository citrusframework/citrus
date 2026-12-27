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

package org.citrusframework.yaml.container;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.citrusframework.TestActionBuilder;
import org.citrusframework.api.container.TestActionContainer;
import org.citrusframework.api.yaml.SchemaProperty;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.ReferenceResolverAware;
import org.citrusframework.util.StringUtils;
import org.citrusframework.yaml.TestActions;

public class Container implements TestActionBuilder<TestActionContainer>, ReferenceResolverAware {

    private String reference;
    private final List<TestActions> actions = new ArrayList<>();
    private ReferenceResolver referenceResolver;

    @SchemaProperty(description = "The reference to the custom test action container in the bean registry.")
    public void setReference(String reference) {
        this.reference = reference;
    }

    @SchemaProperty(description = "The reference to the custom test action container in the bean registry.")
    public void setRef(String reference) {
        this.reference = reference;
    }

    @SchemaProperty(description = "The actions to execute inside the custom container.")
    public void setActions(List<TestActions> actions) {
        this.actions.clear();
        if (actions != null) {
            this.actions.addAll(actions);
        }
    }

    @Override
    public TestActionContainer build() {
        if (!StringUtils.hasText(reference) || referenceResolver == null
                || !referenceResolver.isResolvable(reference, TestActionContainer.class)) {
            throw new CitrusRuntimeException(String.format("Unable to resolve test action container with reference '%s'", reference));
        }

        TestActionContainer container = referenceResolver.resolve(reference, TestActionContainer.class);
        if (!actions.isEmpty()) {
            List<TestActionBuilder<?>> builders = actions.stream()
                    .map(TestActions::get)
                    .collect(Collectors.toList());

            builders.stream()
                    .filter(action -> action instanceof ReferenceResolverAware)
                    .forEach(action -> ((ReferenceResolverAware) action).setReferenceResolver(referenceResolver));

            container.setActions(builders.stream()
                    .map(TestActionBuilder::build)
                    .collect(Collectors.toList()));
        }

        return container;
    }

    @Override
    public void setReferenceResolver(ReferenceResolver referenceResolver) {
        this.referenceResolver = referenceResolver;
    }
}
