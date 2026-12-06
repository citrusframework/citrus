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
package org.citrusframework.xml.actions;

import jakarta.xml.bind.annotation.XmlAttribute;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlRootElement;
import jakarta.xml.bind.annotation.XmlTransient;

import org.citrusframework.TestActionBuilder;
import org.citrusframework.TestActor;
import org.citrusframework.actions.SendMessageAction;
import org.citrusframework.endpoint.Endpoint;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.ReferenceResolverAware;

@XmlRootElement(name = "send")
public class Send implements TestActionBuilder<SendMessageAction>, ReferenceResolverAware {

    private final SendMessageAction.SendMessageActionBuilder<?, ?, ?> builder;

    private String endpoint;
    private String actor;
    private ReferenceResolver referenceResolver;

    public Send() {
        this(new SendMessageAction.Builder());
    }

    public Send(SendMessageAction.SendMessageActionBuilder<?, ?, ?> builder) {
        this.builder = builder;
    }

    @XmlElement
    public void setDescription(String value) {
        builder.description(value);
    }

    @XmlElement(required = true)
    public void setMessage(Message message) {
        MessageSupport.configureMessage(builder, message);

        if (message.schema != null || message.schemaRepository != null) {
            builder.message()
                    .schemaValidation(message.isSchemaValidation() == null || message.isSchemaValidation())
                    .schema(message.schema)
                    .schemaRepository(message.schemaRepository);
        } else if (message.isSchemaValidation() != null) {
            builder.message().schemaValidation(message.isSchemaValidation());
        }
    }

    @XmlElement
    public void setExtract(Message.Extract value) {
        MessageSupport.configureExtract(builder, value);
    }

    @XmlAttribute(name = "endpoint")
    private void setEndpointAttribute(String value) {
        setEndpoint(value);
    }

    public void setEndpoint(String value) {
        this.endpoint = value;
        builder.endpoint(value);
    }

    @XmlTransient
    public String getEndpoint() {
        return endpoint;
    }

    @XmlTransient
    public void setEndpoint(Endpoint endpoint) {
        builder.endpoint((String) null);
        builder.endpoint(endpoint);
    }

    @XmlAttribute
    public void setActor(String value) {
        this.actor = value;
    }

    @XmlAttribute
    public void setFork(Boolean value) {
        builder.fork(value);
    }

    @Override
    public SendMessageAction build() {
        if (referenceResolver != null) {
            if (actor != null) {
                builder.actor(referenceResolver.resolve(actor, TestActor.class));
            }
        }

        return doBuild();
    }

    /**
     * Subclasses may add additional building logic here.
     */
    protected SendMessageAction doBuild() {
        return builder.build();
    }

    @Override
    public void setReferenceResolver(ReferenceResolver referenceResolver) {
        builder.setReferenceResolver(referenceResolver);
        this.referenceResolver = referenceResolver;
    }
}
