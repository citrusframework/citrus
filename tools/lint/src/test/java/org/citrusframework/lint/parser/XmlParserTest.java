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

package org.citrusframework.lint.parser;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import javax.xml.transform.stream.StreamSource;

import com.sun.net.httpserver.HttpServer;
import org.citrusframework.lint.model.Source;
import org.citrusframework.lint.rules.Rule;
import org.junit.jupiter.api.Test;
import org.xml.sax.SAXException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class XmlParserTest {
    private static final String NS = "http://citrusframework.org/schema/xml/testcase";

    @Test
    void keepsOriginalColumnsAndBlocksExternalResolution() throws Exception {
        var source = xml("<test name=\"😀${id}\"/>");
        var root = parse(source);
        assertEquals(NS, root.namespace());
        assertEquals(14, source.position(root.field("name").orElseThrow().offset(2)).column());
        for (String text : new String[]{"<c:test name='😀${id}' xmlns:c='" + NS + "'/>",
                "<test\r\n name = '😀${id}'/>"}) {
            assertEquals(text.indexOf('$'), parse(xml(text)).field("name").orElseThrow().offset(2));
        }

        var externalReads = new AtomicInteger();
        var server = HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            externalReads.incrementAndGet();
            exchange.sendResponseHeaders(403, -1);
            exchange.close();
        });
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/external";
            for (String target : new String[]{url, "file:///external.xml"}) {
                var attempts = new AtomicInteger();
                for (String document : new String[]{
                        "<!DOCTYPE test [<!ENTITY e SYSTEM '" + target + "'>]><test>&e;</test>",
                        "<!DOCTYPE test SYSTEM '" + target + "'><test/>"}) {
                    var result = XmlParser.parse(xml(document), Limits.defaults(), id -> attempts.incrementAndGet());
                    assertTrue(result.root().isEmpty());
                    assertEquals(Rule.DSL_PARSE_ERROR, result.diagnostics().getFirst().rule());
                    assertEquals(0, attempts.get(), document);
                }
            }
            reject("<!DOCTYPE test><test/>");
            reject("<test xmlns:xi='http://www.w3.org/2001/XInclude'><xi:include href='" + url + "'/></test>");
            var hint = xml("<test xmlns='" + NS + "' xmlns:xsi='http://www.w3.org/2001/XMLSchema-instance'"
                    + " xsi:schemaLocation='" + NS + " " + url + "'/>");
            assertEquals(NS, parse(hint).namespace());
            String schema = "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema' targetNamespace='" + NS + "'>";
            var local = XmlSecurity.schema((schema + "<xs:element name='test'/></xs:schema>").getBytes(StandardCharsets.UTF_8));
            var validator = XmlSecurity.validator(local);
            validator.setResourceResolver((type, namespace, publicId, systemId, base) -> {
                externalReads.incrementAndGet();
                throw new AssertionError("Unexpected resolution of " + systemId);
            });
            validator.validate(new StreamSource(new StringReader(hint.text())));
            assertThrows(SAXException.class, () -> XmlSecurity.validator(local).validate(new StreamSource(
                    new StringReader("<!DOCTYPE test SYSTEM '" + url + "'>" + hint.text()))));
            var importing = schema + "<xs:import namespace='urn:external' schemaLocation='" + url + "'/></xs:schema>";
            assertThrows(SAXException.class, () -> XmlSecurity.schema(importing.getBytes(StandardCharsets.UTF_8)));
            assertEquals(0, externalReads.get());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void mapsEntitiesAndCdataAcrossComments() {
        String text = "<?xml version='1.0'?><!-- <x> --><test name='&amp;&#x1f600;${a}'>"
                + "<echo>abc\r\n&amp;<!-- skip --><?pi ok?><![CDATA[<&${b}]]>${c}</echo></test>";
        var root = parse(xml(text));
        assertEquals(text.indexOf("${a}"), root.field("name").orElseThrow().offset(3));
        var echo = root.items().getFirst();
        assertEquals("abc\n&<&${b}${c}", echo.text());
        assertEquals(text.indexOf("${b}"), echo.offset(7));
        assertEquals(text.indexOf("${c}"), echo.offset(11));
    }

    @Test
    void handlesXml11LineBreaks() {
        String text = "<?xml version='1.1'?><test\u0085name='x'>abc\r\u0085${id}</test>";
        var root = parse(xml(text));
        assertEquals("x", root.field("name").orElseThrow().text());
        assertEquals(text.indexOf('$'), root.offset(4));
    }

    @Test
    void respectsExplicitNamespacesAndLimits() {
        for (String ns : new String[]{"", "urn:other"}) {
            var result = XmlParser.parse(xml("<test xmlns='" + ns + "'/>"), Limits.defaults());
            assertEquals(Rule.DSL_ROOT_ERROR, result.diagnostics().getFirst().rule());
        }
        var root = parse(xml("<test xmlns:p='urn:payload'><echo/><p:item/><body xmlns=''><child/></body></test>"));
        assertEquals(NS, root.items().getFirst().namespace());
        assertEquals("urn:payload", root.items().get(1).namespace());
        assertEquals("", root.items().getLast().items().getFirst().namespace());
        for (Limits limits : new Limits[]{new Limits(10, 5, 0, 10), new Limits(100, 1, 0, 10),
                new Limits(100, 5, 0, 2)}) {
            assertTrue(XmlParser.parse(xml("<test><echo name='a'/></test>"), limits).root().isEmpty());
        }
        reject("<test><echo></test>");
    }

    private static Source xml(String text) {
        return new Source(Path.of("Test.xml"), Source.Format.XML, text);
    }

    private static MarkedNode parse(Source source) {
        var result = XmlParser.parse(source, Limits.defaults());
        assertTrue(result.diagnostics().isEmpty(), result.diagnostics()::toString);
        return result.root().orElseThrow();
    }

    private static void reject(String text) {
        var result = XmlParser.parse(xml(text), Limits.defaults());
        assertTrue(result.root().isEmpty());
        assertEquals(Rule.DSL_PARSE_ERROR, result.diagnostics().getFirst().rule());
    }
}
