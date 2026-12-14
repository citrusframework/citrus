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

package org.citrusframework.camel.config.handler;

import org.citrusframework.camel.config.xml.*;
import org.springframework.beans.factory.xml.NamespaceHandlerSupport;

/**
 * @since 2.4
 *
 * @deprecated Use {@code citrus-spring-xml} ({@code http://citrusframework.org/schema/xml/testcase}) instead.
 */
@Deprecated(since = "5.3.0")
public class CitrusCamelTestcaseNamespaceHandler extends NamespaceHandlerSupport {

    public void init() {
        registerBeanDefinitionParser("create-routes", new CreateCamelRouteActionParser());
        registerBeanDefinitionParser("start-routes", new StartCamelRouteActionParser());
        registerBeanDefinitionParser("stop-routes", new StopCamelRouteActionParser());
        registerBeanDefinitionParser("remove-routes", new RemoveCamelRouteActionParser());
        registerBeanDefinitionParser("control-bus", new CamelControlBusActionParser());
    }
}
