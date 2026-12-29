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

package org.citrusframework.xml.schema;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.xml.XMLConstants;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.xml.sax.SAXException;

public class TestCaseSchemaTest {

    private static final String SCHEMA_PATH = "org/citrusframework/schema/xml/testcase/";
    private static final String SCHEMA = SCHEMA_PATH + "citrus-testcase.xsd";
    private static final Pattern VERSIONED_SCHEMA_PATTERN = Pattern.compile("citrus-testcase-.*\\.xsd");
    private static final String TEST_CASE_NAMESPACE = "http://citrusframework.org/schema/xml/testcase";
    private static final String SAMPLE ="org/citrusframework/xml/schema/schema-sample.xml";

    @Test
    public void shouldKeepSchemaCopiesIdentical() throws IOException, URISyntaxException {
        Assertions.assertArrayEquals(readResource(SCHEMA), readResource(findVersionedSchema()));
    }

    @Test
    public void shouldCompileVersionedSchema() throws SAXException, IOException, URISyntaxException {
        Assertions.assertNotNull(loadSchema(findVersionedSchema()));
    }

    @Test
    public void shouldValidateSchemaSample() throws SAXException, IOException {
        validate(loadSchema(SCHEMA), SAMPLE);
    }

    @Test
    public void shouldValidateKafkaXmlAgainstVersionedSchema() throws SAXException, IOException, URISyntaxException {
        validate(loadSchema(findVersionedSchema()), "org/citrusframework/xml/schema/kafka-send.citrus.it.xml");
    }

    @Test
    public void shouldValidateKafkaMistypedKeyHeaderNames() throws SAXException, IOException {
        String xml = """
                <test name="KafkaEndpoints" xmlns="http://citrusframework.org/schema/xml/testcase">
                  <endpoints>
                    <kafka name="default" topic="orders" mistyped-key-header-names="CamelKafkaKey,KafkaKey"/>
                    <kafka><asynchronous name="async" topic="orders" mistyped-key-header-names="CamelKafkaKey,KafkaKey"/></kafka>
                    <kafka><synchronous name="sync" topic="orders" mistyped-key-header-names="CamelKafkaKey,KafkaKey"/></kafka>
                  </endpoints>
                  <actions/>
                </test>
                """;
        loadSchema(SCHEMA).newValidator().validate(new StreamSource(new StringReader(xml)));
    }

    @Test
    public void shouldRejectKafkaSendWithoutMessage() throws SAXException, IOException {
        Schema schema = loadSchema(SCHEMA);
        String xml = """
                <test name="KafkaSendInvalid" xmlns="http://citrusframework.org/schema/xml/testcase">
                  <actions>
                    <kafka>
                      <send endpoint="kafkaProducer" key="order-123"/>
                    </kafka>
                  </actions>
                </test>
                """;
        Assertions.assertThrows(SAXException.class,
                () -> schema.newValidator().validate(new StreamSource(new StringReader(xml))));
    }

    @ParameterizedTest
    @MethodSource("xmlTestCases")
    public void shouldValidateXmlTestCase(String testCase) throws SAXException, IOException {
        validate(loadSchema(SCHEMA), testCase);
    }

    static Stream<Arguments> xmlTestCases() throws IOException, URISyntaxException {
        // test-classes/org/citrusframework/xml/schema/schema-sample.xml
        Path root = Path.of(getResource(SAMPLE).toURI()).getParent().getParent().getParent().getParent().getParent();
        try (Stream<Path> files = Files.walk(root.resolve("org/citrusframework/xml"))) {
            List<String> testCases = files.filter(file -> file.getFileName().toString().endsWith(".citrus.it.xml"))
                    .filter(TestCaseSchemaTest::usesTestCaseNamespace)
                    .map(file -> root.relativize(file).toString().replace('\\', '/'))
                    .sorted()
                    .toList();
            Assertions.assertFalse(testCases.isEmpty());
            return testCases.stream().map(Arguments::of);
        }
    }

    /**
     * The versioned schema copy is renamed on every version bump
     * (e.g. citrus-testcase-5.3.0-SNAPSHOT.xsd), so resolve it by pattern
     * instead of a hardcoded name.
     */
    private String findVersionedSchema() throws URISyntaxException, IOException {
        Path dir = Path.of(getResource(SCHEMA).toURI()).getParent();
        try (Stream<Path> files = Files.list(dir)) {
            List<String> candidates = files.map(path -> path.getFileName().toString())
                    .filter(name -> VERSIONED_SCHEMA_PATTERN.matcher(name).matches())
                    .sorted()
                    .toList();
            Assertions.assertEquals(1, candidates.size(),
                    "Expected exactly one versioned testcase schema, found: " + candidates);
            return SCHEMA_PATH + candidates.get(0);
        }
    }

    private static boolean usesTestCaseNamespace(Path file) {
        try {
            return Files.readString(file).contains(TEST_CASE_NAMESPACE);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Loads the schema with full schema checking enabled so that strict constraints such as
     * Unique Particle Attribution are verified, too.
     */
    private Schema loadSchema(String path) throws SAXException {
        SchemaFactory factory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
        factory.setFeature("http://apache.org/xml/features/validation/schema-full-checking", true);
        return factory.newSchema(getResource(path));
    }

    private void validate(Schema schema, String path) throws SAXException, IOException {
        try (InputStream in = getResource(path).openStream()) {
            schema.newValidator().validate(new StreamSource(in, path));
        }
    }

    private byte[] readResource(String path) throws IOException {
        try (InputStream in = getResource(path).openStream()) {
            return in.readAllBytes();
        }
    }

    private static URL getResource(String path) {
        URL resource = TestCaseSchemaTest.class.getClassLoader().getResource(path);
        Assertions.assertNotNull(resource, "Missing classpath resource: " + path);
        return resource;
    }
}
