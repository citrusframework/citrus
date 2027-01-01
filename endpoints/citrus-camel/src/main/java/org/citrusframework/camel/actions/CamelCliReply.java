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

package org.citrusframework.camel.actions;

import java.util.regex.Pattern;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.citrusframework.actions.ReceiveMessageAction;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.message.Message;
import org.citrusframework.spi.Resource;

/**
 * Reads and validates the reply that the Camel CLI send command saves with the {@code --reply-file} option.
 */
final class CamelCliReply {

    /** Fails on trailing tokens to detect values that are not a single escaped Json String */
    private static final JsonMapper MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    /** Marker that Camel adds to the end of a message body that exceeds the size limit */
    private static final Pattern CLIPPED_BODY = Pattern.compile("\\.\\.\\. \\[Body clipped after \\d+ [^\\]]*]$");

    private CamelCliReply() {
        // prevent instantiation of utility class
    }

    /**
     * Reads the message body from given reply file content.
     * @return the message body or an empty String when the reply has no body.
     */
    static String readBody(String content) {
        JsonNode reply;
        try {
            reply = MAPPER.readTree(content);
        } catch (JsonProcessingException e) {
            throw new CitrusRuntimeException("Failed to parse reply of Camel CLI send command: '%s'".formatted(content), e);
        }

        JsonNode exception = reply.path("exception");
        if (exception.isObject()) {
            throw new CitrusRuntimeException("Camel integration failed to process the message: %s: %s"
                    .formatted(exception.path("type").asText(), exception.path("message").asText()));
        }

        if (!reply.path("message").isObject()) {
            throw new CitrusRuntimeException("Missing reply message for Camel CLI send command, status is '%s'"
                    .formatted(reply.path("status").asText()));
        }

        JsonNode value = reply.path("message").path("body").path("value");
        if (value.isMissingNode() || value.isNull()) {
            return "";
        }

        String body = unescape(value.asText());
        if (CLIPPED_BODY.matcher(body).find()) {
            throw new CitrusRuntimeException("Unable to use the reply of Camel CLI send command, " +
                    "because Camel has clipped the message body due to its size");
        }

        return body;
    }

    /**
     * Camel escapes the message body before it is added to the Json reply, so the value is still an escaped Json String
     * after parsing the reply. Keeps values that are not a valid escaped Json String.
     */
    private static String unescape(String value) {
        try {
            return MAPPER.readValue("\"" + value + "\"", String.class);
        } catch (JsonProcessingException e) {
            return value;
        }
    }

    /**
     * Validates the reply message with given expected body the same way as a receive message action.
     */
    static void validate(Message reply, String expectedBody, TestContext context) {
        ReplyValidationBuilder builder = new ReplyValidationBuilder();
        builder.message().body(expectedBody);
        builder.validate(reply, context);
    }

    /**
     * Validates the reply message with given expected body the same way as a receive message action.
     */
    static void validate(Message reply, Resource expectedBody, TestContext context) {
        ReplyValidationBuilder builder = new ReplyValidationBuilder();
        builder.message().body(expectedBody);
        builder.validate(reply, context);
    }

    /**
     * Receive action that validates a given reply message instead of receiving a message from an endpoint.
     */
    private static final class ReplyValidation extends ReceiveMessageAction {

        private ReplyValidation(ReplyValidationBuilder builder) {
            super(builder);
        }

        private void validate(Message reply, TestContext context) {
            validateMessage(reply, context);
        }
    }

    private static final class ReplyValidationBuilder extends ReceiveMessageAction.Builder {

        private ReplyValidationBuilder() {
            // the message store derives the name from the endpoint by default, but there is no endpoint
            message().name("camel:cli:cmd-send(reply)");
        }

        @Override
        public ReplyValidation doBuild() {
            return new ReplyValidation(this);
        }

        private void validate(Message reply, TestContext context) {
            ((ReplyValidation) build()).validate(reply, context);
        }
    }
}
