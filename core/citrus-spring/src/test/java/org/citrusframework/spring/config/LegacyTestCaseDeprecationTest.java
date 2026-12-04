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

package org.citrusframework.spring.config;

import org.citrusframework.spring.SpringXmlTestLoader;
import org.citrusframework.spring.config.handler.CitrusConfigNamespaceHandler;
import org.citrusframework.spring.config.handler.CitrusTestCaseNamespaceHandler;
import org.citrusframework.spring.config.xml.AbstractEndpointParser;
import org.citrusframework.spring.config.xml.AbstractMessageActionParser;
import org.citrusframework.spring.config.xml.ActionContainerParser;
import org.citrusframework.spring.config.xml.BaseTestCaseParser;
import org.citrusframework.spring.config.xml.DescriptionElementParser;
import org.citrusframework.spring.config.xml.DirectEndpointParser;
import org.citrusframework.spring.config.xml.EchoActionParser;
import org.citrusframework.spring.config.xml.ReceiveMessageActionParser;
import org.citrusframework.spring.config.xml.SendMessageActionParser;
import org.citrusframework.spring.config.xml.SequenceAfterTestParser;
import org.citrusframework.spring.config.xml.SequenceBeforeSuiteParser;
import org.citrusframework.spring.config.xml.TemplateParser;
import org.citrusframework.spring.config.xml.TestCaseParser;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class LegacyTestCaseDeprecationTest {

    @SuppressWarnings("deprecation")
    @ParameterizedTest
    @ValueSource(classes = {
            CitrusTestCaseNamespaceHandler.class, CitrusNamespaceParserRegistry.class, TestCaseFactory.class,
            TestCaseParser.class, BaseTestCaseParser.class, SendMessageActionParser.class,
            ReceiveMessageActionParser.class, EchoActionParser.class, TemplateParser.class,
            TemplateParser.TemplateFactoryBean.class, AbstractMessageActionParser.class, DescriptionElementParser.class
    })
    void deprecatesLegacyTestCaseType(Class<?> type) {
        Deprecated deprecation = type.getAnnotation(Deprecated.class);
        assertNotNull(deprecation, type.getName());
        assertEquals("5.3.0", deprecation.since(), type.getName());
    }

    @ParameterizedTest
    @ValueSource(classes = {
            SpringXmlTestLoader.class, CitrusConfigNamespaceHandler.class, ActionContainerParser.class,
            AbstractEndpointParser.class, DirectEndpointParser.class, SequenceBeforeSuiteParser.class,
            SequenceAfterTestParser.class
    })
    void retainsSharedSpringXmlType(Class<?> type) {
        assertFalse(type.isAnnotationPresent(Deprecated.class), type.getName());
    }
}
