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
package org.citrusframework.kafka.yaml;

import java.util.List;

import org.citrusframework.TestAction;
import org.citrusframework.TestActionBuilder;
import org.citrusframework.TestActor;
import org.citrusframework.actions.SendMessageAction;
import org.citrusframework.api.yaml.SchemaProperty;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.api.yaml.SchemaType;
import org.citrusframework.kafka.message.KafkaMessageHeaders;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.ReferenceResolverAware;
import org.citrusframework.yaml.actions.Message;
import org.citrusframework.yaml.actions.MessageSupport;

@SchemaType(oneOf = { "send" })
public class Kafka implements TestActionBuilder<TestAction>, ReferenceResolverAware {

    public static final String KAFKA_GROUP = "kafka";
    public static final String KAFKA_MODULE = "citrus-kafka";

    private SendMessageAction.SendMessageActionBuilder<?, ?, ?> builder;

    private Send send;
    private String description;
    private String actor;
    private ReferenceResolver referenceResolver;

    @SchemaProperty(advanced = true, description = "Test action description printed when the action is executed.")
    public void setDescription(String value) {
        this.description = value;
        if (builder != null) {
            builder.description(value);
        }
    }

    @SchemaProperty(advanced = true, description = "Name of the test actor that sends this message. The named actor controls whether the simulated send is enabled (citrus.test.actor.<name>.enabled). When unset, the default test actor runs.")
    public void setActor(String value) {
        this.actor = value;
    }

    @SchemaProperty(kind = SchemaProperty.Kind.ACTION, group = KAFKA_GROUP, module = KAFKA_MODULE, description = "Send a message to a Kafka topic.")
    public void setSend(Send value) {
        this.send = value;
        SendMessageAction.SendMessageActionBuilder<?, ?, ?> sendBuilder = new SendMessageAction.Builder()
                .name("kafka:send");

        value.configure(sendBuilder);
        if (description != null) {
            sendBuilder.description(description);
        }
        sendBuilder.endpoint(value.endpoint);
        if (value.fork != null) {
            sendBuilder.fork(value.fork);
        }
        if (value.key != null) {
            sendBuilder.message().header(KafkaMessageHeaders.MESSAGE_KEY, value.key);
        }
        if (referenceResolver != null) {
            sendBuilder.setReferenceResolver(referenceResolver);
        }

        this.builder = sendBuilder;
    }

    @Override
    public TestAction build() {
        if (builder == null) {
            throw new CitrusRuntimeException("Missing Kafka send operation");
        }

        String actorName = actor != null ? actor : (send != null ? send.actor : null);
        if (referenceResolver != null && actorName != null) {
            builder.actor(referenceResolver.resolve(actorName, TestActor.class));
        }

        return builder.build();
    }

    @Override
    public void setReferenceResolver(ReferenceResolver referenceResolver) {
        this.referenceResolver = referenceResolver;
        if (builder != null) {
            builder.setReferenceResolver(referenceResolver);
        }
    }

    public static class Send extends Message {

        private String endpoint;
        private String key;
        private String actor;
        private String description;
        private Boolean fork;
        private Extract extract;
        private List<Processor> process;
        private List<Processor> transform;

        @SchemaProperty(required = true, description = "The Kafka producer endpoint name or URI. Uses an endpoint URI or references an endpoint name.")
        public void setEndpoint(String value) {
            this.endpoint = value;
        }

        @SchemaProperty(description = "Kafka record key for the sent message. Sets the internal citrus_kafka_messageKey header used by the Kafka endpoint as the ProducerRecord key.")
        public void setKey(String value) {
            this.key = value;
        }

        @SchemaProperty(advanced = true, description = "Name of the test actor that sends this message. The named actor controls whether the simulated send is enabled (citrus.test.actor.<name>.enabled). When unset, the default test actor runs.")
        public void setActor(String value) {
            this.actor = value;
        }

        @SchemaProperty(advanced = true, description = "Test action description printed when the action is executed.")
        public void setDescription(String value) {
            this.description = value;
        }

        @SchemaProperty(description = "When set the send operation does not block while waiting for the response.")
        public void setFork(Boolean value) {
            this.fork = value;
        }

        @SchemaProperty(
                metadata = { @SchemaProperty.MetaData( key = "$comment", value = "group:extract") },
                description = "Extract message content to test variables before the message is sent.")
        public void setExtract(Extract value) {
            this.extract = value;
        }

        @SchemaProperty(
                metadata = { @SchemaProperty.MetaData( key = "$comment", value = "group:process") },
                description = "Process the message content before it is sent.")
        public void setProcess(List<Processor> processors) {
            this.process = processors;
        }

        @SchemaProperty(
                metadata = { @SchemaProperty.MetaData( key = "$comment", value = "group:transform") },
                description = "Transforms the message content before the message is validated.")
        public void setTransform(List<Processor> processors) {
            this.transform = processors;
        }

        @SchemaProperty(advanced = true, description = "The schema to use for message validation.")
        public void setSchema(String value) {
            this.schema = value;
        }

        @SchemaProperty(advanced = true, description = "The schema repository to use for message validation.")
        public void setSchemaRepository(String value) {
            this.schemaRepository = value;
        }

        @SchemaProperty(advanced = true, description = "Enables or disables schema validation for the message.")
        public void setSchemaValidation(Boolean value) {
            this.schemaValidation = value;
        }

        protected void configure(SendMessageAction.SendMessageActionBuilder<?, ?, ?> builder) {
            MessageSupport.configureMessage(builder, this);

            if (schema != null || schemaRepository != null) {
                builder.message()
                        .schemaValidation(schemaValidation == null || schemaValidation)
                        .schema(schema)
                        .schemaRepository(schemaRepository);
            } else if (schemaValidation != null) {
                builder.message().schemaValidation(schemaValidation);
            }

            if (extract != null) {
                MessageSupport.configureExtract(builder, extract);
            }
            if (process != null) {
                for (Processor processor : process) {
                    MessageSupport.configureProcessOrTransform(builder, processor);
                }
            }
            if (transform != null) {
                for (Processor processor : transform) {
                    MessageSupport.configureProcessOrTransform(builder, processor);
                }
            }

            if (description != null) {
                builder.description(description);
            }
        }
    }
}
