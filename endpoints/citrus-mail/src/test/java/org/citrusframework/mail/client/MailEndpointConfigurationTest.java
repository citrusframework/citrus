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

package org.citrusframework.mail.client;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class MailEndpointConfigurationTest {

    private final MailEndpointConfiguration configuration = new MailEndpointConfiguration();

    @Test
    public void shouldStorePort() {
        configuration.setPort(25000);

        Assertions.assertEquals("25000", configuration.getJavaMailProperties().getProperty("mail.smtp.port"));
    }

    @Test
    public void shouldUseDefaultPortWhenNotPositive() {
        configuration.setPort(25000);
        configuration.setPort(-1);

        Assertions.assertNull(configuration.getJavaMailProperties().getProperty("mail.smtp.port"));

        configuration.setPort(0);

        Assertions.assertNull(configuration.getJavaMailProperties().getProperty("mail.smtp.port"));
    }

    @Test
    public void shouldApplyHostAndPortToNewProtocol() {
        configuration.setHost("localhost");
        configuration.setPort(2525);

        configuration.setProtocol("smtps");

        Assertions.assertEquals("localhost", configuration.getJavaMailProperties().getProperty("mail.smtps.host"));
        Assertions.assertEquals("2525", configuration.getJavaMailProperties().getProperty("mail.smtps.port"));
        Assertions.assertNull(configuration.getJavaMailProperties().getProperty("mail.smtp.host"));
        Assertions.assertNull(configuration.getJavaMailProperties().getProperty("mail.smtp.port"));
    }

    @Test
    public void shouldNotKeepPropertiesWithoutProtocol() {
        configuration.setHost("localhost");
        configuration.setPort(2525);

        configuration.setProtocol(null);
        configuration.setHost("other");
        configuration.setPort(2526);

        Assertions.assertFalse(configuration.getJavaMailProperties().containsKey("mail.smtp.host"));
        Assertions.assertFalse(configuration.getJavaMailProperties().containsKey("mail.smtp.port"));
        Assertions.assertFalse(configuration.getJavaMailProperties().containsKey("mail.null.host"));
        Assertions.assertFalse(configuration.getJavaMailProperties().containsKey("mail.null.port"));
    }
}
