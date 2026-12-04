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

package org.citrusframework.spring.xml;

import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.UnmarshalException;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.citrusframework.TestActionBuilder;
import org.citrusframework.endpoint.Endpoint;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.SimpleReferenceResolver;
import org.citrusframework.xml.XmlTestCase;
import org.citrusframework.xml.actions.ExpectTimeout;
import org.citrusframework.xml.actions.Receive;
import org.citrusframework.xml.actions.Send;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.context.support.StaticApplicationContext;
import org.w3c.dom.Element;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpringXmlBeanSupportTest {

    private final JAXBContext jaxbContext = SpringXmlBeanSupport.createJaxbContext();

    @Test
    void shouldCollectNestedEndpointAwareActionsOnUnmarshal() throws Exception {
        Element element = parseElement("""
                <test xmlns="http://citrusframework.org/schema/xml/testcase" name="NestedTest">
                    <actions>
                        <sequential>
                            <actions>
                                <send endpoint="ep1"><message><body>hi</body></message></send>
                                <conditional when="true">
                                    <actions>
                                        <receive endpoint="ep2"><message><body>hi</body></message></receive>
                                    </actions>
                                </conditional>
                            </actions>
                        </sequential>
                        <expect-timeout endpoint="ep3"/>
                    </actions>
                    <finally>
                        <send endpoint="ep4"><message><body>bye</body></message></send>
                    </finally>
                </test>
                """);

        var result = SpringXmlBeanSupport.unmarshal(element, jaxbContext, XmlTestCase.class);
        assertEquals("NestedTest", result.value().getTestCase().getName());
        assertEquals(4, result.endpointAwareActions().size());
        assertInstanceOf(Send.class, result.endpointAwareActions().get(0));
        assertInstanceOf(Receive.class, result.endpointAwareActions().get(1));
        assertInstanceOf(ExpectTimeout.class, result.endpointAwareActions().get(2));
        assertInstanceOf(Send.class, result.endpointAwareActions().get(3));
    }

    @Test
    void shouldUnmarshalSpiCustomAction() throws Exception {
        Element element = parseElement("""
                <custom-spi xmlns="http://citrusframework.org/schema/xml/test-ext" beanRef="localBean"/>
                """);

        var result = SpringXmlBeanSupport.unmarshal(element, jaxbContext, TestActionBuilder.class);
        assertEquals("org.citrusframework.spring.xml.fixture.CustomSpiAction", result.value().getClass().getName());
    }

    @Test
    void shouldIdentifyAnUnknownRootInTheJaxbCause() throws Exception {
        Element element = parseElement("""
                <unknown-element xmlns="http://citrusframework.org/schema/xml/testcase"/>
                """);
        var failure = assertThrows(BeanCreationException.class,
                () -> SpringXmlBeanSupport.unmarshal(element, jaxbContext, TestActionBuilder.class));
        assertTrue(failure.getMessage().contains("unknown-element"));
        var cause = assertInstanceOf(UnmarshalException.class, failure.getCause());
        assertTrue(cause.getMessage().contains("unexpected element"));
        assertTrue(cause.getMessage().contains("unknown-element"));
    }

    @Test
    void shouldResolveSpringEndpointsOnlyForEndpointBeansAndSkipDynamicOrNonEndpointBeans() {
        StaticApplicationContext ctx = new StaticApplicationContext();
        Endpoint springEndpoint = Mockito.mock(Endpoint.class);
        ctx.getBeanFactory().registerSingleton("myEndpoint", springEndpoint);
        ctx.getBeanFactory().registerSingleton("nonEndpointBean", "just-a-string");
        ctx.refresh();

        Send springSend = new Send();
        springSend.setEndpoint("myEndpoint");
        Send dynamicSend = new Send();
        dynamicSend.setEndpoint("direct:foo");
        Receive varReceive = new Receive();
        varReceive.setEndpoint("${epVar}");
        // The matching Spring bean has the wrong type.
        ExpectTimeout nonEndpointTimeout = new ExpectTimeout();
        nonEndpointTimeout.setEndpoint("nonEndpointBean");

        SpringXmlBeanSupport.resolveSpringEndpoints(
                List.of(springSend, dynamicSend, varReceive, nonEndpointTimeout), ctx);

        assertSame(springEndpoint, springSend.build().getEndpoint());
        assertNull(dynamicSend.build().getEndpoint());
        assertEquals("direct:foo", dynamicSend.build().getEndpointUri());
        assertNull(varReceive.build().getEndpoint());
        assertEquals("${epVar}", varReceive.build().getEndpointUri());
        assertNull(nonEndpointTimeout.build().getEndpoint());
        assertEquals("nonEndpointBean", nonEndpointTimeout.build().getEndpointUri());
    }

    @Test
    void shouldMergeParentChildAndFallbackInHierarchicalReferenceResolver() {
        StaticApplicationContext parent = new StaticApplicationContext();
        Endpoint parentEp = Mockito.mock(Endpoint.class);
        Endpoint overriddenParentEp = Mockito.mock(Endpoint.class);
        parent.getBeanFactory().registerSingleton("parentEp", parentEp);
        parent.getBeanFactory().registerSingleton("sharedEp", overriddenParentEp);
        parent.refresh();

        StaticApplicationContext child = new StaticApplicationContext(parent);
        Endpoint childEp = Mockito.mock(Endpoint.class);
        Endpoint childOverrideEp = Mockito.mock(Endpoint.class);
        child.getBeanFactory().registerSingleton("childEp", childEp);
        child.getBeanFactory().registerSingleton("sharedEp", childOverrideEp);
        child.refresh();

        SimpleReferenceResolver fallback = new SimpleReferenceResolver();
        Endpoint fallbackEp = Mockito.mock(Endpoint.class);
        fallback.bind("fallbackEp", fallbackEp);

        ReferenceResolver resolver = SpringXmlBeanSupport.createReferenceResolver(child, fallback);

        assertTrue(resolver.isResolvable("parentEp", Endpoint.class));
        assertTrue(resolver.isResolvable("childEp", Endpoint.class));
        assertTrue(resolver.isResolvable("fallbackEp", Endpoint.class));
        assertSame(parentEp, resolver.resolve("parentEp", Endpoint.class));
        assertSame(childEp, resolver.resolve("childEp", Endpoint.class));
        assertSame(childOverrideEp, resolver.resolve("sharedEp", Endpoint.class));

        // The child bean takes precedence when names overlap.
        Map<String, Endpoint> all = resolver.resolveAll(Endpoint.class);
        assertEquals(4, all.size());
        assertSame(parentEp, all.get("parentEp"));
        assertSame(childEp, all.get("childEp"));
        assertSame(childOverrideEp, all.get("sharedEp"));
        assertSame(fallbackEp, all.get("fallbackEp"));

        // Local bind does not leak into fallback
        resolver.bind("runtimeBound", "value");
        assertTrue(resolver.isResolvable("runtimeBound"));
        assertFalse(fallback.isResolvable("runtimeBound"));
    }

    private static Element parseElement(String xml) throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setNamespaceAware(true);
        return dbf.newDocumentBuilder()
                .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)))
                .getDocumentElement();
    }
}
