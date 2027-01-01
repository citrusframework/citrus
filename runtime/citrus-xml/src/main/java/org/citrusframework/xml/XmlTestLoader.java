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

package org.citrusframework.xml;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBElement;
import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.Unmarshaller;
import javax.xml.XMLConstants;
import org.citrusframework.TestActionBuilder;
import org.citrusframework.TestActionSourceLocations;
import org.citrusframework.TestSource;
import org.citrusframework.TestSourceLocation;
import org.citrusframework.api.common.MultiTestLoader;
import org.citrusframework.api.common.MultiTestRun;
import org.citrusframework.api.common.TestLoader;
import org.citrusframework.api.common.TestSourceAware;
import org.citrusframework.base.DefaultTestCaseRunner;
import org.citrusframework.common.DefaultTestLoader;
import org.citrusframework.common.MultiTestDefinition;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.spi.ReferenceResolverAware;
import org.citrusframework.spi.Resource;
import org.citrusframework.spi.Resources;
import org.citrusframework.util.FileUtils;
import org.xml.sax.ContentHandler;
import org.xml.sax.DTDHandler;
import org.xml.sax.EntityResolver;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.Locator;
import org.xml.sax.SAXException;
import org.xml.sax.SAXNotRecognizedException;
import org.xml.sax.SAXNotSupportedException;
import org.xml.sax.XMLReader;

import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParserFactory;
import javax.xml.transform.sax.SAXSource;

/**
 * Loads test case from given XML source.
 */
public class XmlTestLoader extends DefaultTestLoader implements TestSourceAware, MultiTestLoader {

    private TestSource source;

    /** Parse result of a single-test source kept by {@link #openMultiTest()} for the next load */
    private XmlTestCase parsed;

    private final JAXBContext jaxbContext;

    public static final String TEST_NS = "http://citrusframework.org/schema/xml/testcase";

    private static final XMLInputFactory XML_INPUT_FACTORY = XMLInputFactory.newFactory();

    /** Elements that only a single test case accepts, never the root of a test suite */
    private static final Set<String> MULTI_TEST_ELEMENTS = Set.of(
            "tests", "before-all", "before-each", "after-each", "after-all");

    /** Elements that a test case accepts */
    private static final Set<String> TEST_CASE_ELEMENTS = Set.of(
            "description", "variables", "endpoints", "configuration", "actions", "finally");

    static {
        XML_INPUT_FACTORY.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        XML_INPUT_FACTORY.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
    }

    /**
     * Default constructor.
     */
    public XmlTestLoader() {
        try {
            jaxbContext = JAXBContext.newInstance("org.citrusframework.xml");
        } catch (JAXBException e) {
            throw new CitrusRuntimeException("Failed to create XMLTestLoader instance", e);
        }
    }

    /**
     * Constructor with context file and parent application context field.
     */
    public XmlTestLoader(Class<?> testClass, String testName, String packageName) {
        this();

        this.testClass = testClass;
        this.testName = testName;
        this.packageName = packageName;
    }

    @Override
    public Optional<MultiTestRun> openMultiTest() {
        initializeTestContext();

        String xmlSource = readSource();
        try {
            Object file = parse(xmlSource);
            if (file instanceof XmlTestFile testFile) {
                return Optional.of(createMultiTestRun(xmlSource, testFile));
            }
            if (file instanceof XmlTestCase testCase) {
                parsed = testCase;
                return Optional.empty();
            }
        } catch (JAXBException e) {
            throw new CitrusRuntimeException("Failed to load XML test with name '" + testName + "'", e);
        }

        throw unsupportedRoot(xmlSource);
    }

    /**
     * Creates the run of a multi-test file. Each test case of the run comes from a new parse of the source.
     */
    private MultiTestRun createMultiTestRun(String xmlSource, XmlTestFile file) {
        MultiTestDefinition definition = file.toDefinition(testName);
        definition.validate(definition.getName());

        return createMultiTestRun(definition, () -> parseTestFile(xmlSource).toDefinition(testName));
    }

    private XmlTestFile parseTestFile(String xmlSource) {
        try {
            return (XmlTestFile) parse(xmlSource);
        } catch (JAXBException e) {
            throw new CitrusRuntimeException("Failed to load XML test with name '" + testName + "'", e);
        }
    }

    private String readSource() {
        try {
            return FileUtils.readToString(getSource().getSourceFile());
        } catch (IOException e) {
            throw new CitrusRuntimeException("Failed to load XML test with name '" + testName + "'", e);
        }
    }

    private Object parse(String xmlSource) throws JAXBException {
        validateStructure(xmlSource);

        Object result = unmarshal(jaxbContext, applyNamespace(xmlSource), getSource().getFilePath());

        return result instanceof JAXBElement<?> element ? element.getValue() : result;
    }

    /**
     * Unmarshals the given XML source while recording the source location of each test action builder.
     */
    static Object unmarshal(JAXBContext jaxbContext, String xmlSource, String filePath) throws JAXBException {
        Unmarshaller unmarshaller = jaxbContext.createUnmarshaller();

        SourceLocationHolder holder = new SourceLocationHolder();
        holder.source = xmlSource;
        unmarshaller.setListener(new Unmarshaller.Listener() {
            @Override
            public void beforeUnmarshal(Object target, Object parent) {
                if (target instanceof TestActionBuilder<?> builder && holder.locator != null
                        && holder.locator.getLineNumber() > 0) {
                    TestActionSourceLocations.register(builder,
                            locateElementStart(filePath, holder.source, holder.locator));
                }
            }
        });

        return unmarshaller.unmarshal(
                new SAXSource(createReader(holder), new InputSource(new StringReader(xmlSource))));
    }

    private static XMLReader createReader(SourceLocationHolder holder) {
        try {
            SAXParserFactory factory = SAXParserFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setXIncludeAware(false);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            return new LocatorCapturingReader(factory.newSAXParser().getXMLReader(), holder);
        } catch (ParserConfigurationException | SAXException e) {
            throw new CitrusRuntimeException("Failed to create XML reader", e);
        }
    }

    /**
     * Derives the start position of the element currently being unmarshalled from its source text.
     * The SAX locator points right after the (possibly multi-line) start tag, so scan back to the
     * opening '<' of the element. Falls back to the raw locator position when no element start is found.
     */
    private static TestSourceLocation locateElementStart(String filePath, String source, Locator locator) {
        int fallbackLine = locator.getLineNumber();
        int fallbackColumn = locator.getColumnNumber();
        if (source == null || fallbackLine < 1 || fallbackColumn < 1) {
            return new TestSourceLocation(filePath, fallbackLine, fallbackColumn);
        }

        int offset = 0;
        int line = 1;
        int column = 1;
        while (offset < source.length() && (line < fallbackLine || (line == fallbackLine && column < fallbackColumn))) {
            if (source.charAt(offset++) == '\n') {
                line++;
                column = 1;
            } else {
                column++;
            }
        }

        int start = -1;
        int i = offset - 1;
        // Skip the closing '>' of the start tag the locator points to.
        if (i >= 0 && source.charAt(i) == '>') {
            i--;
        }
        for (; i >= 0; i--) {
            char c = source.charAt(i);
            if (c == '<') {
                start = i;
                break;
            }
            if (c == '>') {
                break;
            }
        }
        if (start < 0) {
            return new TestSourceLocation(filePath, fallbackLine, fallbackColumn);
        }

        int startLine = 1;
        int startColumn = 1;
        for (int j = 0; j < start; j++) {
            if (source.charAt(j) == '\n') {
                startLine++;
                startColumn = 1;
            } else {
                startColumn++;
            }
        }
        return new TestSourceLocation(filePath, startLine, startColumn);
    }

    /** Mutable holder for the SAX document locator, which reports the current parse position. */
    private static final class SourceLocationHolder {
        private Locator locator;
        private String source;
    }

    /** Delegating XMLReader that wraps the content handler set by JAXB to capture the document locator. */
    private static final class LocatorCapturingReader implements XMLReader {

        private final XMLReader delegate;
        private final SourceLocationHolder holder;

        private LocatorCapturingReader(XMLReader delegate, SourceLocationHolder holder) {
            this.delegate = delegate;
            this.holder = holder;
        }

        @Override
        public ContentHandler getContentHandler() {
            return delegate.getContentHandler();
        }

        @Override
        public void setContentHandler(ContentHandler handler) {
            delegate.setContentHandler(new LocatorCapturingHandler(handler, holder));
        }

        @Override
        public DTDHandler getDTDHandler() {
            return delegate.getDTDHandler();
        }

        @Override
        public void setDTDHandler(DTDHandler handler) {
            delegate.setDTDHandler(handler);
        }

        @Override
        public EntityResolver getEntityResolver() {
            return delegate.getEntityResolver();
        }

        @Override
        public void setEntityResolver(EntityResolver resolver) {
            delegate.setEntityResolver(resolver);
        }

        @Override
        public ErrorHandler getErrorHandler() {
            return delegate.getErrorHandler();
        }

        @Override
        public void setErrorHandler(ErrorHandler handler) {
            delegate.setErrorHandler(handler);
        }

        @Override
        public boolean getFeature(String name) throws SAXNotRecognizedException, SAXNotSupportedException {
            return delegate.getFeature(name);
        }

        @Override
        public void setFeature(String name, boolean value) throws SAXNotRecognizedException, SAXNotSupportedException {
            delegate.setFeature(name, value);
        }

        @Override
        public Object getProperty(String name) throws SAXNotRecognizedException, SAXNotSupportedException {
            return delegate.getProperty(name);
        }

        @Override
        public void setProperty(String name, Object value) throws SAXNotRecognizedException, SAXNotSupportedException {
            delegate.setProperty(name, value);
        }

        @Override
        public void parse(InputSource input) throws SAXException, IOException {
            delegate.parse(input);
        }

        @Override
        public void parse(String systemId) throws SAXException, IOException {
            delegate.parse(systemId);
        }
    }

    /** Delegating content handler that records the SAX locator position into the holder. */
    private static final class LocatorCapturingHandler implements ContentHandler {

        private final ContentHandler delegate;
        private final SourceLocationHolder holder;

        private LocatorCapturingHandler(ContentHandler delegate, SourceLocationHolder holder) {
            this.delegate = delegate;
            this.holder = holder;
        }

        @Override
        public void setDocumentLocator(Locator locator) {
            holder.locator = locator;
            delegate.setDocumentLocator(locator);
        }

        @Override
        public void startDocument() throws SAXException {
            delegate.startDocument();
        }

        @Override
        public void endDocument() throws SAXException {
            delegate.endDocument();
        }

        @Override
        public void startPrefixMapping(String prefix, String uri) throws SAXException {
            delegate.startPrefixMapping(prefix, uri);
        }

        @Override
        public void endPrefixMapping(String prefix) throws SAXException {
            delegate.endPrefixMapping(prefix);
        }

        @Override
        public void startElement(String uri, String localName, String qName, org.xml.sax.Attributes atts) throws SAXException {
            delegate.startElement(uri, localName, qName, atts);
        }

        @Override
        public void endElement(String uri, String localName, String qName) throws SAXException {
            delegate.endElement(uri, localName, qName);
        }

        @Override
        public void characters(char[] ch, int start, int length) throws SAXException {
            delegate.characters(ch, start, length);
        }

        @Override
        public void ignorableWhitespace(char[] ch, int start, int length) throws SAXException {
            delegate.ignorableWhitespace(ch, start, length);
        }

        @Override
        public void processingInstruction(String target, String data) throws SAXException {
            delegate.processingInstruction(target, data);
        }

        @Override
        public void skippedEntity(String name) throws SAXException {
            delegate.skippedEntity(name);
        }
    }

    @Override
    public void doLoad() {
        try {
            XmlTestCase tc = parsed;
            parsed = null;

            if (tc == null) {
                String xmlText = FileUtils.readToString(getSource().getSourceFile());
                Object file;
                try {
                    file = parse(xmlText);
                } catch (JAXBException e) {
                    throw context.handleError(testName, packageName,
                            "Failed to load XML test with name '" + testName + "'", e);
                }

                if (file instanceof XmlTestFile testFile) {
                    runMultiTest(createMultiTestRun(xmlText, testFile));
                    return;
                }
                if (!(file instanceof XmlTestCase testCase)) {
                    throw unsupportedRoot(xmlText);
                }

                tc = testCase;
            }

            testCase = tc.getTestCase();
            testCase.setTestClass(testClass);
            testCase.setPackageName(packageName);
            if (runner instanceof DefaultTestCaseRunner) {
                ((DefaultTestCaseRunner) runner).setTestCase(testCase);
            }

            Stream.concat(testCase.getActionBuilders().stream(), testCase.getFinalActionBuilders().stream())
                    .filter(action -> ReferenceResolverAware.class.isAssignableFrom(action.getClass()))
                    .map(ReferenceResolverAware.class::cast)
                    .forEach(action -> action.setReferenceResolver(context.getReferenceResolver()));

            configurer.forEach(handler -> handler.accept(testCase));
            citrus.run(testCase, context);
            handler.forEach(handler -> handler.accept(testCase));
        } catch (IOException e) {
            throw context.handleError(testName, packageName, "Failed to load XML test with name '" + testName + "'", e);
        }
    }

    private CitrusRuntimeException unsupportedRoot(String xmlSource) {
        RootElement root = findRootElement(xmlSource);
        return new CitrusRuntimeException("XML test with name '%s' must have the root element 'test' or 'test-suite' but was '%s'"
                .formatted(testName, root != null ? root.name() : "unknown"));
    }

    /**
     * Rejects elements that a file does not accept. JAXB ignores such elements silently, so a misplaced
     * {@code tests} list or an unknown child of a test would otherwise run as an empty test that passes.
     */
    private static void validateStructure(String xmlSource) {
        Deque<String> path = new ArrayDeque<>();
        String rootName = null;
        String currentTestName = null;

        try {
            XMLStreamReader reader = createReader(xmlSource);
            try {
                while (reader.hasNext()) {
                    int event = reader.next();

                    if (event == XMLStreamConstants.START_ELEMENT) {
                        String elementName = reader.getLocalName();

                        if (path.isEmpty()) {
                            rootName = elementName;
                        } else if ("test".equals(rootName) && MULTI_TEST_ELEMENTS.contains(elementName)) {
                            throw new CitrusRuntimeException("XML test file with the root element 'test' must not declare '%s':"
                                    .formatted(elementName)
                                    + " use the root element 'test-suite' to run several tests");
                        } else if ("test-suite".equals(rootName) && "test".equals(path.peek())) {
                            if (!TEST_CASE_ELEMENTS.contains(elementName)) {
                                throw new CitrusRuntimeException("Test '%s' must not declare '%s'"
                                        .formatted(currentTestName, elementName));
                            }
                        }

                        if ("test".equals(elementName) && "tests".equals(path.peek())) {
                            currentTestName = reader.getAttributeValue(null, "name");
                        }

                        path.push(elementName);
                    } else if (event == XMLStreamConstants.END_ELEMENT) {
                        path.pop();
                    }
                }
            } finally {
                reader.close();
            }
        } catch (XMLStreamException e) {
            // Malformed XML is reported by the unmarshaller with the proper error message
        }
    }

    /**
     * Automatically applies Citrus test namespace if none is set on the root element.
     */
    public static String applyNamespace(String xmlSource) {
        RootElement root = findRootElement(xmlSource);
        if (root == null || root.hasNamespace()) {
            return xmlSource;
        }

        return xmlSource.substring(0, root.insertionIndex())
                + " xmlns=\"" + TEST_NS + "\""
                + xmlSource.substring(root.insertionIndex());
    }

    private static RootElement findRootElement(String xmlSource) {
        try {
            XMLStreamReader reader = createReader(xmlSource);
            try {
                while (reader.getEventType() != XMLStreamConstants.START_ELEMENT) {
                    if (!reader.hasNext()) {
                        return null;
                    }
                    reader.next();
                }

                boolean hasNamespace = !reader.getPrefix().isEmpty();
                for (int i = 0; i < reader.getNamespaceCount(); i++) {
                    String prefix = reader.getNamespacePrefix(i);
                    if (prefix == null || prefix.isEmpty()) {
                        hasNamespace = true;
                        break;
                    }
                }

                String qualifiedName = reader.getPrefix().isEmpty()
                        ? reader.getLocalName()
                        : reader.getPrefix() + ":" + reader.getLocalName();

                int start = xmlSource.lastIndexOf("<", Math.max(0, reader.getLocation().getCharacterOffset() - 1));
                if (start < 0 || !xmlSource.startsWith("<" + qualifiedName, start)) {
                    return null;
                }

                return new RootElement(reader.getLocalName(), start + qualifiedName.length() + 1, hasNamespace);
            } finally {
                reader.close();
            }
        } catch (XMLStreamException e) {
            return null;
        }
    }

    private static XMLStreamReader createReader(String xmlSource) throws XMLStreamException {
        return XML_INPUT_FACTORY.createXMLStreamReader(new StringReader(xmlSource));
    }

    private record RootElement(String name, int insertionIndex, boolean hasNamespace) {
    }

    /**
     * Gets custom source file for the XML test case. If not set creates default
     * source file path from testName and packageName.
     */
    public TestSource getSource() {
        if (source != null) {
            return source;
        } else {
            String path = packageName.replace('.', '/');
            String fileName = testName.endsWith(FileUtils.FILE_EXTENSION_XML) ? testName : testName + FileUtils.FILE_EXTENSION_XML;
            return new TestSource(TestLoader.XML, testName, Resources.CLASSPATH_RESOURCE_PREFIX + path + "/" + fileName);
        }
    }

    /**
     * Sets custom source file for XML test case.
     */
    @Override
    public void setSource(TestSource source) {
        this.source = source;
        this.parsed = null;
    }

    public XmlTestLoader source(String sourceFile) {
        setSource(new TestSource(TestLoader.XML, FileUtils.getBaseName(FileUtils.getFileName(sourceFile)), sourceFile));
        return this;
    }
}
