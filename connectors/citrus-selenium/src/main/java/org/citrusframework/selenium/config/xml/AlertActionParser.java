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

package org.citrusframework.selenium.config.xml;

import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.spring.config.util.BeanDefinitionParserUtils;
import org.citrusframework.selenium.actions.AlertAction;
import org.citrusframework.util.StringUtils;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.xml.ParserContext;
import org.springframework.util.xml.DomUtils;
import org.w3c.dom.Element;

/**
 * @since 2.7
 *
 * @deprecated Use {@code citrus-spring-xml} ({@code http://citrusframework.org/schema/xml/testcase}) instead.
 */
@Deprecated(since = "5.3.0")
public class AlertActionParser extends AbstractBrowserActionParser {

    @Override
    protected void parseAction(BeanDefinitionBuilder beanDefinition, Element element, ParserContext parserContext) {
        BeanDefinitionParserUtils.setPropertyValue(beanDefinition, element.getAttribute("accept"), "accept");
        BeanDefinitionParserUtils.setPropertyValue(beanDefinition, element.getAttribute("text"), "text");

        Element textElement = DomUtils.getChildElementByTagName(element, "alert-text");
        if (textElement != null) {
            BeanDefinitionParserUtils.setPropertyValue(beanDefinition, DomUtils.getTextValue(textElement), "text");
        }

        String input = element.getAttribute("input");
        Element inputElement = DomUtils.getChildElementByTagName(element, "alert-input");
        if (inputElement != null) {
            String childInput = DomUtils.getTextValue(inputElement);
            if (StringUtils.hasText(input) && StringUtils.hasText(childInput) && !input.equals(childInput)) {
                throw new CitrusRuntimeException("Conflicting alert input attributes 'input' and 'alert-input' - use only one of them");
            }
            if (!StringUtils.hasText(input)) {
                input = childInput;
            }
        }
        BeanDefinitionParserUtils.setPropertyValue(beanDefinition, input, "input");
    }

    @Override
    protected Class<AlertActionFactoryBean> getBrowserActionClass() {
        return AlertActionFactoryBean.class;
    }

    /**
     * Test action factory bean.
     */
    public static class AlertActionFactoryBean extends AbstractSeleniumActionFactoryBean<AlertAction, AlertAction.Builder> {

        private final AlertAction.Builder builder = new AlertAction.Builder();

        /**
         * Sets the accept.
         *
         * @param accept
         */
        public void setAccept(boolean accept) {
            if (accept) {
                builder.accept();
            } else {
                builder.dismiss();
            }
        }

        /**
         * Sets the text.
         *
         * @param text
         */
        public void setText(String text) {
            builder.text(text);
        }

        /**
         * Sets the prompt input.
         * @param input
         */
        public void setInput(String input) {
            builder.input(input);
        }

        @Override
        public AlertAction getObject() {
            return builder.build();
        }

        @Override
        public Class<?> getObjectType() {
            return AlertAction.class;
        }

        /**
         * Obtains the builder.
         * @return the builder implementation.
         */
        @Override
        public AlertAction.Builder getBuilder() {
            return builder;
        }
    }
}
