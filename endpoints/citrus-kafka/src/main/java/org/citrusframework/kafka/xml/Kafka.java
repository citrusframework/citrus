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
package org.citrusframework.kafka.xml;

import jakarta.xml.bind.annotation.XmlAttribute;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlRootElement;
import jakarta.xml.bind.annotation.XmlTransient;
import jakarta.xml.bind.annotation.XmlType;

import org.citrusframework.TestActionBuilder;
import org.citrusframework.TestActor;
import org.citrusframework.actions.SendMessageAction;
import org.citrusframework.endpoint.Endpoint;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.kafka.message.KafkaMessageHeaders;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.ReferenceResolverAware;
import org.citrusframework.xml.actions.Message;
import org.citrusframework.xml.actions.MessageSupport;

@XmlRootElement(name = "kafka")
public class Kafka implements TestActionBuilder<SendMessageAction>, ReferenceResolverAware {

    private Send send;
    private String description;
    private String actor;
    private ReferenceResolver referenceResolver;

    @XmlElement
    public void setDescription(String value) {
        this.description = value;
    }

    @XmlAttribute
    public void setActor(String value) {
        this.actor = value;
    }

    @XmlElement(name = "send", required = true)
    public void setSend(Send value) {
        this.send = value;
    }

    @Override
    public SendMessageAction build() {
        if (send == null) {
            throw new CitrusRuntimeException("Missing Kafka send operation");
        }

        if (description != null) {
            send.setDescription(description);
        }
        if (actor != null) {
            send.setActor(actor);
        }
        send.setReferenceResolver(referenceResolver);

        return send.build();
    }

    @Override
    public void setReferenceResolver(ReferenceResolver referenceResolver) {
        this.referenceResolver = referenceResolver;
    }

    @XmlType(name = "KafkaSend", namespace = "http://citrusframework.org/schema/xml/testcase")
    public static class Send implements TestActionBuilder<SendMessageAction>, ReferenceResolverAware {

        private final SendMessageAction.SendMessageActionBuilder<?, ?, ?> builder = new SendMessageAction.Builder();

        private String endpoint;
        private String actor;
        private String key;
        private ReferenceResolver referenceResolver;

        @XmlElement
        public void setDescription(String value) {
            builder.description(value);
        }

        @XmlElement(required = true)
        public void setMessage(Message message) {
            MessageSupport.configureMessage(builder, message);

            if (message.getSchema() != null || message.getSchemaRepository() != null) {
                builder.message()
                        .schemaValidation(message.isSchemaValidation() == null || message.isSchemaValidation())
                        .schema(message.getSchema())
                        .schemaRepository(message.getSchemaRepository());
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

        @XmlAttribute
        public void setKey(String value) {
            this.key = value;
        }

        @Override
        public SendMessageAction build() {
            if (referenceResolver != null && actor != null) {
                builder.actor(referenceResolver.resolve(actor, TestActor.class));
            }

            return doBuild();
        }

        protected SendMessageAction doBuild() {
            if (key != null) {
                builder.message().header(KafkaMessageHeaders.MESSAGE_KEY, key);
            }

            return builder.build();
        }

        @Override
        public void setReferenceResolver(ReferenceResolver referenceResolver) {
            builder.setReferenceResolver(referenceResolver);
            this.referenceResolver = referenceResolver;
        }
    }
}
