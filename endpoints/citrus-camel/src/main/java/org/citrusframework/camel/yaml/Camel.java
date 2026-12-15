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

package org.citrusframework.camel.yaml;

import org.apache.camel.CamelContext;
import org.citrusframework.AbstractTestActionBuilder;
import org.citrusframework.TestAction;
import org.citrusframework.TestActionBuilder;
import org.citrusframework.TestActor;
import org.citrusframework.camel.actions.AbstractCamelAction;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.ReferenceResolverAware;
import org.citrusframework.api.yaml.SchemaProperty;

import static org.citrusframework.api.yaml.SchemaProperty.Kind.ACTION;
import static org.citrusframework.api.yaml.SchemaProperty.Kind.ACTION_GROUP;

public class Camel implements TestActionBuilder<TestAction>, ReferenceResolverAware {

    private static final String CAMEL_GROUP = "camel";
    private static final String CAMEL_MODULE = "citrus-camel";
    private CamelActionBuilderWrapper<?> delegate;

    private String description;
    private String actor;
    private String camelContext;

    private ReferenceResolver referenceResolver;

    @SchemaProperty(advanced = true,
            description = "Test action description printed when the action is executed.")
    public void setDescription(String value) {
        this.description = value;
    }

    @SchemaProperty(advanced = true, description = "The test actor that executes the Camel action.")
    public void setActor(String actor) {
        this.actor = actor;
    }

    @SchemaProperty(description = "Name of the Camel context.")
    public void setCamelContext(String camelContext) {
        this.camelContext = camelContext;
    }

    @SchemaProperty(kind = ACTION, group = CAMEL_GROUP, module=CAMEL_MODULE,
            description = "Connects with the Camel control bus to run operations.")
    public void setControlBus(ControlBus builder) {
        this.delegate = builder;
    }

    @SchemaProperty(kind = ACTION, group = CAMEL_GROUP, module=CAMEL_MODULE,
            description = "Create components in the Camel registry.")
    public void setCreateComponent(CreateComponent builder) {
        this.delegate = builder;
    }

    @SchemaProperty(kind = ACTION, group = CAMEL_GROUP, module=CAMEL_MODULE,
            description = "Create a new Camel context.")
    public void setCreateContext(CreateContext builder) {
        this.delegate = builder;
    }

    @SchemaProperty(kind = ACTION, group = CAMEL_GROUP, module=CAMEL_MODULE,
            description = "Starts the given Camel context.")
    public void setStartContext(StartContext builder) {
        this.delegate = builder;
    }

    @SchemaProperty(kind = ACTION, group = CAMEL_GROUP, module=CAMEL_MODULE,
            description = "Stops the given Camel context.")
    public void setStopContext(StopContext builder) {
        this.delegate = builder;
    }

    @SchemaProperty(kind = ACTION, group = CAMEL_GROUP, module=CAMEL_MODULE,
            description = "Create a new Camel route in the context.")
    public void setCreateRoutes(CreateRoutes builder) {
        this.delegate = builder;
    }

    @SchemaProperty(kind = ACTION, group = CAMEL_GROUP, module=CAMEL_MODULE,
            description = "Start existing Camel routes in the context.")
    public void setStartRoutes(StartRoutes builder) {
        this.delegate = builder;
    }

    @SchemaProperty(kind = ACTION, group = CAMEL_GROUP, module=CAMEL_MODULE,
            description = "Stop given Camel routes.")
    public void setStopRoutes(StopRoutes builder) {
        this.delegate = builder;
    }

    @SchemaProperty(kind = ACTION, group = CAMEL_GROUP, module=CAMEL_MODULE,
            description = "Remove given Camel routes.")
    public void setRemoveRoutes(RemoveRoutes builder) {
        this.delegate = builder;
    }

    @SchemaProperty(kind = ACTION, group = CAMEL_GROUP, module=CAMEL_MODULE,
            description = "Verify a Camel route existence and status.")
    public void setVerifyRoute(VerifyRoute builder) {
        this.delegate = builder;
    }

    @SchemaProperty(kind = ACTION, group = CAMEL_GROUP, module=CAMEL_MODULE,
            description = "Verify Camel route statistics such as completed or failed exchanges.")
    public void setVerifyRouteStats(VerifyRouteStats builder) {
        this.delegate = builder;
    }

    @SchemaProperty(kind = ACTION, group = CAMEL_GROUP, module=CAMEL_MODULE,
            description = "Reset Camel route statistics.")
    public void setResetRouteStats(ResetRouteStats builder) {
        this.delegate = builder;
    }

    @SchemaProperty(kind = ACTION_GROUP, group = CAMEL_GROUP, module=CAMEL_MODULE,
            description = "Manage Camel infra services.")
    public void setInfra(Infra builder) {
        this.delegate = builder;
    }

    @SchemaProperty(kind = ACTION, group = CAMEL_GROUP, module=CAMEL_MODULE,
            description = "Send a message to a Camel endpoint or Kamelet.")
    public void setSend(CamelSend builder) {
        this.delegate = builder;
    }

    @SchemaProperty(kind = ACTION, group = CAMEL_GROUP, module=CAMEL_MODULE,
            description = "Receive a message from a Camel endpoint or Kamelet.")
    public void setReceive(CamelReceive builder) {
        this.delegate = builder;
    }

    @SchemaProperty(kind = ACTION_GROUP, group = CAMEL_GROUP, module=CAMEL_MODULE,
            description = "Connect with Camel CLI to run commands.")
    public void setCli(Cli builder) {
        this.delegate = builder;
    }

    @Deprecated
    @SchemaProperty(kind = ACTION_GROUP, group = CAMEL_GROUP, module=CAMEL_MODULE,
            description = "Connect with Camel JBang to run commands. Deprecated, please use Camel CLI instead.")
    public void setJbang(Cli builder) {
        setCli(builder);
    }

    @Override
    public TestAction build() {
        if (delegate == null) {
            throw new CitrusRuntimeException("Missing Camel action - please provide proper action details");
        }

        AbstractTestActionBuilder<?, ?> builder = delegate.getBuilder();

        if (builder instanceof ReferenceResolverAware referenceResolverAware) {
            referenceResolverAware.setReferenceResolver(referenceResolver);
        }

        builder.description(description);

        if (referenceResolver != null) {
            if (actor != null) {
                builder.actor(referenceResolver.resolve(actor, TestActor.class));
            }

            if (camelContext != null && builder instanceof AbstractCamelAction.Builder<?, ?> camelActionBuilder) {
                camelActionBuilder.context(referenceResolver.resolve(camelContext, CamelContext.class));
            }
        }

        return builder.build();
    }

    @Override
    public void setReferenceResolver(ReferenceResolver referenceResolver) {
        this.referenceResolver = referenceResolver;
    }
}
