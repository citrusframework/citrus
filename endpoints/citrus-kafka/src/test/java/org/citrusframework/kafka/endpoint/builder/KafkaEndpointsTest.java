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

package org.citrusframework.kafka.endpoint.builder;

import java.io.StringReader;
import java.util.List;
import java.util.Map;
import javax.xml.transform.stream.StreamSource;

import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBException;
import org.citrusframework.endpoint.EndpointBuilder;
import org.citrusframework.kafka.endpoint.KafkaEndpoint;
import org.citrusframework.kafka.endpoint.KafkaEndpointBuilder;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.Constructor;

public class KafkaEndpointsTest {

    @Test
    public void shouldLookupEndpoints() {
        Map<String, EndpointBuilder<?>> endpointBuilders = EndpointBuilder.lookup();
        Assertions.assertTrue(endpointBuilders.containsKey("kafka"));
        Assertions.assertTrue(endpointBuilders.containsKey("kafka.sync"));
        Assertions.assertTrue(endpointBuilders.containsKey("kafka.async"));
    }

    @Test
    public void shouldLookupEndpoint() {
        Assertions.assertTrue(EndpointBuilder.lookup("kafka").isPresent());
        Assertions.assertEquals(KafkaEndpointsBuilder.class, EndpointBuilder.lookup("kafka").get().getClass());
        Assertions.assertTrue(EndpointBuilder.lookup("kafka.sync").isPresent());
        Assertions.assertEquals(KafkaEndpointBuilder.class, EndpointBuilder.lookup("kafka.sync").get().getClass());
        Assertions.assertTrue(EndpointBuilder.lookup("kafka.async").isPresent());
        Assertions.assertEquals(KafkaEndpointBuilder.class, EndpointBuilder.lookup("kafka.async").get().getClass());
    }

    @Test
    public void shouldConfigureMistypedKeyHeaderNames() {
        KafkaEndpoint endpoint = new KafkaEndpointBuilder()
                .mistypedKeyHeaderNames(List.of("CamelKafkaKey", "KafkaKey"))
                .build();
        Assertions.assertEquals(List.of("CamelKafkaKey", "KafkaKey"),
                endpoint.getEndpointConfiguration().getMistypedKeyHeaderNames());

        KafkaEndpointsBuilder endpointsBuilder = new KafkaEndpointsBuilder();
        endpointsBuilder.setMistypedKeyHeaderNames(List.of("CamelKafkaKey", "KafkaKey"));
        KafkaEndpoint endpointFromBuilder = (KafkaEndpoint) endpointsBuilder.build();
        Assertions.assertEquals(List.of("CamelKafkaKey", "KafkaKey"),
                endpointFromBuilder.getEndpointConfiguration().getMistypedKeyHeaderNames());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{topic: orders, mistypedKeyHeaderNames: [CamelKafkaKey, KafkaKey]}",
            "{asynchronous: {topic: orders, mistypedKeyHeaderNames: [CamelKafkaKey, KafkaKey]}}",
            "{synchronous: {topic: orders, mistypedKeyHeaderNames: [CamelKafkaKey, KafkaKey]}}"
    })
    public void shouldLoadMistypedKeyHeaderNamesFromYaml(String yaml) {
        KafkaEndpointsBuilder builder = new Yaml(new Constructor(KafkaEndpointsBuilder.class, new LoaderOptions())).load(yaml);

        Assertions.assertEquals(List.of("CamelKafkaKey", "KafkaKey"),
                ((KafkaEndpoint) builder.build()).getEndpointConfiguration().getMistypedKeyHeaderNames());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "<kafka %s topic='orders' mistyped-key-header-names='CamelKafkaKey, KafkaKey'/>",
            "<kafka %s><asynchronous topic='orders' mistyped-key-header-names='CamelKafkaKey, KafkaKey'/></kafka>",
            "<kafka %s><synchronous topic='orders' mistyped-key-header-names='CamelKafkaKey, KafkaKey'/></kafka>"
    })
    public void shouldLoadMistypedKeyHeaderNamesFromXml(String xml) throws JAXBException {
        String source = xml.formatted("xmlns='http://citrusframework.org/schema/xml/testcase'");
        KafkaEndpointsBuilder builder = JAXBContext.newInstance(KafkaEndpointsBuilder.class).createUnmarshaller()
                .unmarshal(new StreamSource(new StringReader(source)), KafkaEndpointsBuilder.class).getValue();

        Assertions.assertEquals(List.of("CamelKafkaKey", "KafkaKey"),
                ((KafkaEndpoint) builder.build()).getEndpointConfiguration().getMistypedKeyHeaderNames());
    }
}
