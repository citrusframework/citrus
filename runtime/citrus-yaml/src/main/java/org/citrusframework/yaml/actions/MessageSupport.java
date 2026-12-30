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

package org.citrusframework.yaml.actions;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.message.DefaultMessageProcessors;
import org.citrusframework.message.DelegatingPathExpressionProcessor;
import org.citrusframework.message.MessageHeaderType;
import org.citrusframework.message.MessageProcessorSupport;
import org.citrusframework.message.MessageType;
import org.citrusframework.message.ScriptPayloadBuilder;
import org.citrusframework.message.builder.FileResourceHeaderDataBuilder;
import org.citrusframework.message.builder.FileResourcePayloadBuilder;
import org.citrusframework.base.message.builder.MessageBuilderSupport;
import org.citrusframework.base.message.builder.ReceiveMessageBuilderSupport;
import org.citrusframework.util.ClassLoaderHelper;
import org.citrusframework.util.StringUtils;
import org.citrusframework.validation.DelegatingPayloadVariableExtractor;
import org.citrusframework.validation.interceptor.BinaryMessageProcessor;
import org.citrusframework.validation.interceptor.GzipMessageProcessor;
import org.citrusframework.variable.MessageHeaderVariableExtractor;

public final class MessageSupport {

    private MessageSupport() {
        //prevent instantiation of utility class
    }

    public static void configureMessage(MessageBuilderSupport.MessageActionBuilder<?, ?, ?> builder, Message message) {
        if (message.type != null) {
            if (StringUtils.hasText(message.type)) {
                if (message.type.equalsIgnoreCase(MessageType.GZIP.name())) {
                    builder.message().process(new GzipMessageProcessor());
                }

                if (message.type.equalsIgnoreCase(MessageType.BINARY.name())) {
                    builder.message().process(new BinaryMessageProcessor());
                }
            }

            builder.message().type(message.type);
        }

        if (message.body != null) {
            if (message.body.data != null) {
                builder.message().body(message.body.data.trim());
            }

            if (message.body.resource != null) {
                if (message.body.resource.charset != null) {
                    builder.message().body(new FileResourcePayloadBuilder(message.body.resource.file, message.body.resource.charset));
                } else {
                    builder.message().body(new FileResourcePayloadBuilder(message.body.resource.file));
                }
            }
        }

        configureScriptPayloadBuilder(builder, message);

        if (message.name != null) {
            builder.message().name(message.name);
        }

        Map<String, Object> pathExpressions = new HashMap<>();
        for (Message.Expression expression : message.getExpression()) {
            String pathExpression = expression.path;
            pathExpressions.put(pathExpression, expression.value);
        }

        if (!pathExpressions.isEmpty()) {
            builder.message().process(new DelegatingPathExpressionProcessor.Builder().expressions(pathExpressions).build());
        }

        if (message.dataDictionary != null) {
            builder.message().dictionary(message.dataDictionary);
        }

        for (Message.Header header : message.getHeaders()) {
            if (header.value != null) {
                Object headerValue;
                if (StringUtils.hasText(header.type)) {
                    headerValue = MessageHeaderType.createTypedValue(header.type, header.value);
                } else {
                    headerValue = header.value;
                }

                builder.message().header(header.name, headerValue);
            }

            if (header.data != null) {
                if (header.name != null) {
                    builder.message().header(header.name, header.data);
                } else {
                    builder.message().header(header.data);
                }
            }

            if (header.resource != null) {
                if (header.resource.charset != null) {
                    builder.message().header(new FileResourceHeaderDataBuilder(header.resource.file, header.resource.charset));
                } else {
                    builder.message().header(new FileResourceHeaderDataBuilder(header.resource.file));
                }
            }
        }

        if (message.isHeaderIgnoreCase() != null &&
                (builder.message() instanceof ReceiveMessageBuilderSupport<?, ?, ?> receiveMessageBuilderSupport)) {
            receiveMessageBuilderSupport.headerNameIgnoreCase(message.isHeaderIgnoreCase());
        }
    }

    private static void configureScriptPayloadBuilder(MessageBuilderSupport.MessageActionBuilder<?, ?, ?> builder, Message message) {
        if (message.body != null && message.body.script != null) {
            String scriptType = Optional.ofNullable(message.body.script.getType()).orElse("groovy");

            Optional<ScriptPayloadBuilder> scriptPayloadBuilder = ScriptPayloadBuilder.lookup(scriptType);

            if (scriptPayloadBuilder.isPresent()) {
                if (message.body.script.getValue() != null) {
                    scriptPayloadBuilder.get().setScript(message.body.script.getValue().trim());
                }

                if (message.body.script.getFile() != null) {
                    if (message.body.script.getCharset() != null) {
                        scriptPayloadBuilder.get().setFile(message.body.script.getFile(), message.body.script.getCharset());
                    } else {
                        scriptPayloadBuilder.get().setFile(message.body.script.getFile());
                    }
                }

                builder.message().body(scriptPayloadBuilder.get());
            } else {
                throw new CitrusRuntimeException(String.format("Failed to resolve script payload builder for type '%s'", scriptType));
            }
        }
    }

    public static void configureExtract(MessageBuilderSupport.MessageActionBuilder<?, ?, ?> builder, Message.Extract value) {
        if (!value.getHeader().isEmpty()) {
            Map<String, Object> expressions = new LinkedHashMap<>();
            for (Message.Extract.Header extract : value.getHeader()) {
                expressions.put(extract.name, extract.variable);
            }
            builder.message().extract(new MessageHeaderVariableExtractor.Builder()
                    .expressions(expressions));
        }

        if (!value.getBody().isEmpty()) {
            Map<String, Object> expressions = new LinkedHashMap<>();
            for (Message.Extract.Expression extract : value.getBody()) {
                String pathExpression = extract.path;

                //construct pathExpression with explicit result-type, like boolean:/TestMessage/Value
                if (extract.resultType != null) {
                    pathExpression = extract.resultType + ":" + pathExpression;
                }

                expressions.put(pathExpression, extract.variable);
            }
            builder.message().extract(new DelegatingPayloadVariableExtractor.Builder()
                    .expressions(expressions));
        }
    }

    public static void configureProcessOrTransform(MessageBuilderSupport.MessageActionBuilder<?, ?, ?> builder,
                                                   Message.Processor value) {
        MessageProcessorSupport processors = new DefaultMessageProcessors();

        if (value.getGzip() != null) {
            if (StringUtils.hasText(value.getGzip().getEncoding())) {
                builder.process(processors.toGzip().encoding(value.getGzip().getEncoding()));
            } else {
                builder.process(processors.toGzip());
            }
        }

        if (value.getBinary() != null) {
            if (StringUtils.hasText(value.getBinary().getEncoding())) {
                builder.process(processors.toBinary().encoding(value.getBinary().getEncoding()));
            } else {
                builder.process(processors.toBinary());
            }
        }

        if (value.getXpath() != null) {
            builder.process(processors.xpath()
                    .expressions(value.getXpath().getExpressions()
                            .stream()
                            .collect(Collectors.toMap(Message.Processor.Expression::getPath,
                                    Message.Processor.Expression::getValue)))
            );
        }

        if (value.getJson() != null) {
            builder.process(processors.jsonPath()
                    .expressions(value.getJson().getExpressions()
                            .stream()
                            .collect(Collectors.toMap(Message.Processor.Expression::getPath,
                                    Message.Processor.Expression::getValue)))
            );
        }

        if (value.getCamel() != null) {
            Message.Processor.Camel camel = value.getCamel();
            if (StringUtils.hasText(camel.getProcessor())) {
                builder.process(camel.getProcessor());
            }

            if (camel.getConvertBodyTo() != null) {
                try {
                    builder.process(processors.camel().convertBodyTo(
                            Class.forName(camel.getConvertBodyTo().getType(), false,
                                    ClassLoaderHelper.getClassLoader())));
                } catch (ClassNotFoundException e) {
                    throw new CitrusRuntimeException("Failed to load type %s"
                            .formatted(camel.getConvertBodyTo().getType()), e);
                }
            }

            if (camel.getMarshal() != null) {
                builder.process(processors.camel().dataFormat()
                        .spec(value.getCamel().getMarshal())
                        .operation("Marshal"));
            }

            if (camel.getUnmarshal() != null) {
                builder.process(processors.camel().dataFormat()
                        .spec(value.getCamel().getUnmarshal())
                        .operation("Unmarshal"));
            }

            if (camel.getTransform() != null) {
                builder.process(processors.camel().transform()
                        .spec(value.getCamel().getTransform()));
            }
        }
    }
}
