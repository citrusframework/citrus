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

import org.citrusframework.actions.ReceiveMessageAction;
import org.citrusframework.camel.endpoint.KameletEndpointBuilder;
import org.citrusframework.yaml.actions.Message;
import org.citrusframework.yaml.actions.MessageSupport;
import org.citrusframework.yaml.actions.Receive;
import org.citrusframework.api.yaml.SchemaProperty;

public class CamelReceive implements CamelActionBuilderWrapper<ReceiveMessageAction.Builder> {

    private final ReceiveMessageAction.Builder builder = new ReceiveMessageAction.Builder();

    @SchemaProperty(description = "Kamelet endpoint configuration.")
    public void setKamelet(CamelSend.Kamelet kamelet) {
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

    @SchemaProperty(description = "The expected message to receive.")
    public void setMessage(Message message) {
        MessageSupport.configureMessage(builder, message);
    }

    @SchemaProperty(description = "Receive timeout in milliseconds.")
    public void setTimeout(Integer timeout) {
        builder.timeout(timeout);
    }

    @SchemaProperty(description = "Message select expression to selectively receive a message.")
    public void setSelect(String select) {
        builder.selector(select);
    }

    @SchemaProperty(description = "Message selector used to selectively receive a message.")
    public void setSelector(Receive.Selector selector) {
        if (selector.getValue() != null) {
            builder.selector(selector.getValue());
        }
    }

    @SchemaProperty(description = "Explicit message validator reference.")
    public void setValidator(String validator) {
        builder.validator(validator);
    }

    @SchemaProperty(description = "Explicit message validator references (comma-separated).")
    public void setValidators(String validators) {
        for (String v : validators.split(",")) {
            builder.validator(v.trim());
        }
    }

    @SchemaProperty(description = "Explicit message header validator reference.")
    public void setHeaderValidator(String headerValidator) {
        builder.getHeaderValidationContext().validator(headerValidator);
    }

    @SchemaProperty(description = "Explicit message header validator references (comma-separated).")
    public void setHeaderValidators(String headerValidators) {
        for (String v : headerValidators.split(",")) {
            builder.getHeaderValidationContext().validator(v.trim());
        }
    }

    @SchemaProperty(description = "Validation expressions evaluated on the message.")
    public void setValidate(List<Receive.Validate> validate) {
    }

    @SchemaProperty(description = "Extract message content to test variables after the message validation.")
    public void setExtract(Message.Extract extract) {
        MessageSupport.configureExtract(builder, extract);
    }

    @SchemaProperty(description = "Process the message content when received.")
    public void setProcess(List<Message.Processor> processors) {
        for (Message.Processor processor : processors) {
            MessageSupport.configureProcessOrTransform(builder, processor);
        }
    }

    @Override
    public ReceiveMessageAction.Builder getBuilder() {
        return builder;
    }
}
