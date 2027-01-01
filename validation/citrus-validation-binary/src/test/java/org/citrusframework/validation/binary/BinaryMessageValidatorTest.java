/*
 * Copyright the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.citrusframework.validation.binary;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.ValidationException;
import org.citrusframework.message.DefaultMessage;
import org.citrusframework.validation.context.DefaultMessageValidationContext;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

public class BinaryMessageValidatorTest {

    private final BinaryMessageValidator validator = new BinaryMessageValidator();

    @ParameterizedTest
    @CsvSource({"1", "1023", "1024", "1025", "5000"})
    public void shouldAcceptEqualContent(int size) {
        validate(content(size), content(size));
    }

    @ParameterizedTest
    @CsvSource({"12,5", "1024,1000", "1025,1024", "2000,1500", "5000,1024"})
    public void shouldRejectReceivedContentWithAdditionalBytes(int receivedSize, int controlSize) {
        ValidationException exception = Assertions.assertThrows(ValidationException.class,
                () -> validate(content(receivedSize), content(controlSize)));
        Assertions.assertTrue(exception.getMessage().startsWith("Control input stream reached end-of-stream"),
                exception.getMessage());
    }

    @ParameterizedTest
    @CsvSource({"0,5", "5,12", "1000,1024", "1024,1025", "1500,2000", "1024,5000"})
    public void shouldRejectTruncatedReceivedContent(int receivedSize, int controlSize) {
        ValidationException exception = Assertions.assertThrows(ValidationException.class,
                () -> validate(content(receivedSize), content(controlSize)));
        Assertions.assertTrue(exception.getMessage().startsWith("Received input stream reached end-of-stream"),
                exception.getMessage());
    }

    @Test
    public void shouldRejectDifferentContent() {
        byte[] received = content(2000);
        received[1999]++;

        Assertions.assertThrows(ValidationException.class, () -> validate(received, content(2000)));
    }

    @Test
    public void shouldReportMismatchOnMultiByteContent() {
        byte[] control = "éééééééééééééé".getBytes(StandardCharsets.UTF_8); // 28 bytes, 14 characters
        byte[] received = control.clone();
        received[received.length - 1] = 0;

        ValidationException exception = Assertions.assertThrows(ValidationException.class,
                () -> validate(received, control));
        Assertions.assertTrue(exception.getMessage().startsWith("Received input stream is not equal to given control"),
                exception.getMessage());
    }

    @Test
    public void shouldAcceptEqualContentReadInDifferentChunks() {
        validate(chunked(content(1500)), content(1500));
        validate(content(1500), chunked(content(1500)));
    }

    @Test
    public void shouldSkipValidationWithoutControlContent() {
        validate(content(5), new byte[0]);
    }

    private void validate(Object received, Object control) {
        validator.validateMessage(new DefaultMessage(received), new DefaultMessage(control),
                new TestContext(), new DefaultMessageValidationContext());
    }

    /**
     * Provides the content in several chunks, as streams may return fewer bytes than requested.
     */
    private static InputStream chunked(byte[] content) {
        return new SequenceInputStream(new ByteArrayInputStream(content, 0, 100),
                new SequenceInputStream(new ByteArrayInputStream(content, 100, 100),
                        new ByteArrayInputStream(content, 200, content.length - 200)));
    }

    /**
     * Creates content with given size where shorter content is always a prefix of longer content.
     */
    private static byte[] content(int size) {
        byte[] content = new byte[5000];
        for (int i = 0; i < content.length; i++) {
            content[i] = (byte) (i % 251);
        }
        return Arrays.copyOf(content, size);
    }
}
