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

package org.citrusframework.message.processor.camel;

import org.citrusframework.message.MessageProcessor;

public interface CamelMessageProcessors extends MessageProcessor.Builder<MessageProcessor, CamelMessageProcessors> {

    CamelMessageProcessors camelContext(Object camelContext);

    CamelKameletProcessorBuilder<?, ?> kamelet();

    CamelMessageProcessorBuilder<?, ?> process();

    CamelRouteProcessorBuilder<?, ?> route();

    CamelDataFormatMessageProcessorBuilder<?, ?> dataFormat();

    CamelDataFormatClause<? extends MessageProcessor.Builder<?, ?>, ?> marshal();

    CamelDataFormatClause<? extends MessageProcessor.Builder<?, ?>, ?> unmarshal();

    CamelExpressionClause<?, ?, ?> transform();

    CamelTransformMessageProcessorBuilder<?, ?, ?, ?> convertBodyTo(Class<?> type);

    interface Factory {

        /**
         * Fluent API action building entry method used in Java DSL.
         */
        CamelMessageProcessors camel();

        default CamelMessageProcessors camel(Object camelContext) {
            return camel().camelContext(camelContext);
        }

    }
}
