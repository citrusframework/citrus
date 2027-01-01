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

package org.citrusframework.validation.binary;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.ReadableByteChannel;
import java.util.Arrays;

import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.ValidationException;
import org.citrusframework.message.Message;
import org.citrusframework.message.MessageType;
import org.citrusframework.validation.DefaultMessageValidator;
import org.citrusframework.api.yaml.SchemaType;
import org.citrusframework.validation.context.ValidationContext;

/**
 * Message validator compares binary streams. Assumes control
 * message payload is convertable to an input stream, so we can compare the stream data with buffer read.
 */
@SchemaType(name = "binary", module = "citrus-validation-binary",
        description = "Validates binary message payloads by comparing stream data byte-by-byte.")
public class BinaryMessageValidator extends DefaultMessageValidator {

    private static final int BUFFER_SIZE = 1024;

    @Override
    public void validateMessage(Message receivedMessage, Message controlMessage,
                                TestContext context, ValidationContext validationContext) throws ValidationException {
        try (InputStream receivedInput = receivedMessage.getPayload(InputStream.class);
             InputStream controlInput = controlMessage.getPayload(InputStream.class)) {

            logger.debug("Start binary message validation");

            ReadableByteChannel receivedBytes = Channels.newChannel(receivedInput);
            ReadableByteChannel controlBytes = Channels.newChannel(controlInput);

            ByteBuffer receivedBuffer = ByteBuffer.allocateDirect(BUFFER_SIZE);
            ByteBuffer controlBuffer = ByteBuffer.allocateDirect(BUFFER_SIZE);

            ByteArrayOutputStream receivedResult = new ByteArrayOutputStream();
            ByteArrayOutputStream controlResult = new ByteArrayOutputStream();
            while (true) {
                // bytes left in the buffer from the previous round still need to be compared
                boolean receivedFinished = receivedBytes.read(receivedBuffer) == -1 && receivedBuffer.position() == 0;
                boolean controlFinished = controlBytes.read(controlBuffer) == -1 && controlBuffer.position() == 0;

                if (receivedFinished && controlFinished) {
                    logger.debug("Binary message validation successful: All values OK");
                    return;
                } else if (receivedFinished) {
                    throw new ValidationException(("Received input stream reached end-of-stream - " +
                            "control input stream is not finished yet"));
                } else if (controlFinished) {
                    if (controlResult.size() > 0) {
                        throw new ValidationException(
                            ("Control input stream reached end-of-stream - " +
                                "received input stream is not finished yet"));
                    } else {
                        // Binary message validation without a specific control message - skip.
                        return;
                    }
                }

                receivedBuffer.flip();
                controlBuffer.flip();

                while (receivedBuffer.hasRemaining() && controlBuffer.hasRemaining()) {
                    byte received = receivedBuffer.get();
                    byte control = controlBuffer.get();

                    receivedResult.write((char)received);
                    controlResult.write((char)control);

                    if (received != control) {
                        logger.debug("Received input stream is not equal - expected '%s', but was '%s'".formatted(controlResult.toString(), receivedResult.toString()));
                        throw new ValidationException(("Received input stream is not equal to given control, " +
                                "expected '%s', but was '%s'").formatted(tail(controlResult), tail(receivedResult)));
                    }
                }

                receivedBuffer.compact();
                controlBuffer.compact();
            }
        } catch (IOException e) {
            throw new ValidationException("Failed to compare binary input streams", e);
        }
    }

    /**
     * Renders the tail of the buffered comparison content for failure messages. Slicing the raw bytes keeps the
     * 25-entry limit and the index base in the same unit, so the tail never runs out of bounds for content
     * whose decoded character count is smaller than its byte count.
     */
    private String tail(ByteArrayOutputStream stream) {
        byte[] bytes = stream.toByteArray();
        int from = Math.max(0, bytes.length - 25);
        return new String(Arrays.copyOfRange(bytes, from, bytes.length));
    }

    @Override
    public boolean supportsMessageType(String messageType, Message message) {
        return messageType.equalsIgnoreCase(MessageType.BINARY.toString());
    }
}
