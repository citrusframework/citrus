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

package org.citrusframework.http.validation;

import java.util.Collections;

import org.citrusframework.context.TestContextFactory;
import org.citrusframework.exceptions.ValidationException;
import org.citrusframework.http.message.HttpMessageHeaders;
import org.citrusframework.message.DefaultMessage;
import org.citrusframework.message.Message;
import org.citrusframework.junit.jupiter.AbstractUnitTest;
import org.citrusframework.validation.DefaultMessageValidatorRegistry;
import org.citrusframework.validation.context.ValidationContext;
import org.citrusframework.validation.context.xml.XmlMessageValidationContext;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class FormUrlEncodedMessageValidatorTest extends AbstractUnitTest {

    /** Class under test */
    private FormUrlEncodedMessageValidator validator = new FormUrlEncodedMessageValidator();
    private ValidationContext validationContext = new XmlMessageValidationContext();

    @Override
    protected TestContextFactory createTestContextFactory() {
        TestContextFactory factory = super.createTestContextFactory();
        factory.setMessageValidatorRegistry(new DefaultMessageValidatorRegistry());
        return factory;
    }

    private String expectedFormData = """
            <form-data xmlns="http://www.citrusframework.org/schema/http/message">
                <content-type>application/x-www-form-urlencoded</content-type>
                <action>/form-test</action>
                <controls>
                    <control name="password">
                        <value>changeit</value>
                    </control>
                    <control name="username">
                        <value>test</value>
                    </control>
                </controls>
            </form-data>""";

    @Test
    public void testValidateMessagePayload() {
        Message controlMessage = new DefaultMessage(expectedFormData);

        Message receivedMessage = new DefaultMessage("password=changeit&username=test")
                                        .setHeader(HttpMessageHeaders.HTTP_CONTENT_TYPE, "application/x-www-form-urlencoded")
                                        .setHeader(HttpMessageHeaders.HTTP_REQUEST_URI, "/form-test");

        validator.validateMessage(receivedMessage, controlMessage, context, Collections.singletonList(validationContext));
    }

    @Test
    public void testValidateMessagePayloadWithEmptyFormValue() {
        Message controlMessage = new DefaultMessage("""
                <form-data xmlns="http://www.citrusframework.org/schema/http/message">
                    <content-type>application/x-www-form-urlencoded</content-type>
                    <action>/form-test</action>
                    <controls>
                        <control name="password">
                            <value>changeit</value>
                        </control>
                        <control name="remember">
                            <value></value>
                        </control>
                    </controls>
                </form-data>""");

        Message receivedMessage = new DefaultMessage("password=changeit&remember=")
                                        .setHeader(HttpMessageHeaders.HTTP_CONTENT_TYPE, "application/x-www-form-urlencoded")
                                        .setHeader(HttpMessageHeaders.HTTP_REQUEST_URI, "/form-test");

        validator.validateMessage(receivedMessage, controlMessage, context, Collections.singletonList(validationContext));
    }

    @Test
    public void testValidationError() {
        Message controlMessage = new DefaultMessage(expectedFormData);

        Message receivedMessage = new DefaultMessage("password=changeit&username=other")
                .setHeader(HttpMessageHeaders.HTTP_CONTENT_TYPE, "application/x-www-form-urlencoded")
                .setHeader(HttpMessageHeaders.HTTP_REQUEST_URI, "/form-test");

        Assertions.assertThrows(ValidationException.class, () ->
                validator.validateMessage(receivedMessage, controlMessage, context, Collections.singletonList(validationContext)));
    }

    @Test
    public void testValidationErrorMissingFormAction() {
        Message controlMessage = new DefaultMessage(expectedFormData);

        Message receivedMessage = new DefaultMessage("password=changeit&username=test");

        Assertions.assertThrows(ValidationException.class, () ->
                validator.validateMessage(receivedMessage, controlMessage, context, Collections.singletonList(validationContext)));
    }
}
