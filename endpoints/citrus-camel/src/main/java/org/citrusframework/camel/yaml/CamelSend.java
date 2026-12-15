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

import java.util.List;
import java.util.Map;

import org.citrusframework.actions.SendMessageAction;
import org.citrusframework.camel.endpoint.KameletEndpointBuilder;
import org.citrusframework.yaml.actions.Message;
import org.citrusframework.yaml.actions.MessageSupport;
import org.citrusframework.api.yaml.SchemaProperty;

public class CamelSend implements CamelActionBuilderWrapper<SendMessageAction.Builder> {

    private final SendMessageAction.Builder builder = new SendMessageAction.Builder();

    @SchemaProperty(description = "Kamelet endpoint configuration.")
    public void setKamelet(Kamelet kamelet) {
        KameletEndpointBuilder kameletBuilder = new KameletEndpointBuilder(kamelet.getName());
        if (kamelet.getParameters() != null) {
            kamelet.getParameters().forEach(kameletBuilder::parameter);
        }
        kameletBuilder.validate();
        builder.endpoint("camel:" + kameletBuilder.buildKameletUri());
    }

    @SchemaProperty(description = "Camel endpoint URI.")
    public void setEndpoint(String endpoint) {
        if (endpoint.startsWith("camel:")) {
            builder.endpoint(endpoint);
        } else {
            builder.endpoint("camel:" + endpoint);
        }
    }

    @SchemaProperty(description = "The message to send.")
    public void setMessage(Message message) {
        MessageSupport.configureMessage(builder, message);
    }

    @SchemaProperty(description = "When set the send operation does not block while waiting for the response.")
    public void setFork(Boolean fork) {
        builder.fork(fork);
    }

    @SchemaProperty(description = "Extract message content to test variables before the message is sent.")
    public void setExtract(Message.Extract extract) {
        MessageSupport.configureExtract(builder, extract);
    }

    @SchemaProperty(description = "Process the message content when sent.")
    public void setProcess(List<Message.Processor> processors) {
        for (Message.Processor processor : processors) {
            MessageSupport.configureProcessOrTransform(builder, processor);
        }
    }

    @Override
    public SendMessageAction.Builder getBuilder() {
        return builder;
    }

    public static class Kamelet {

        private String name;
        private Map<String, Object> parameters;

        public String getName() {
            return name;
        }

        @SchemaProperty(required = true, description = "The Kamelet name.")
        public void setName(String name) {
            this.name = name;
        }

        public Map<String, Object> getParameters() {
            return parameters;
        }

        @SchemaProperty(description = "Kamelet parameters as key-value pairs.")
        public void setParameters(Map<String, Object> parameters) {
            this.parameters = parameters;
        }
    }
}
