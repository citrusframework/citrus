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

package org.citrusframework.jbang.cli.version;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

/**
 * Parses Maven Central responses and provides filtering and sorting of Citrus versions.
 */
public final class VersionCatalog {

    public static final String SORT_VERSION = "version";
    public static final String SORT_DATE = "date";

    private VersionCatalog() {
    }

    public static List<VersionInfo> parseMavenMetadata(String xml, VersionMetadata metadata) {
        Document document;
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setErrorHandler(new ErrorHandler() {
                @Override
                public void warning(SAXParseException exception) throws SAXException {
                    throw exception;
                }

                @Override
                public void error(SAXParseException exception) throws SAXException {
                    throw exception;
                }

                @Override
                public void fatalError(SAXParseException exception) throws SAXException {
                    throw exception;
                }
            });
            document = builder.parse(new InputSource(new StringReader(xml == null ? "" : xml)));
        } catch (Exception e) {
            throw new IllegalArgumentException("Failed to parse Maven Central metadata: " + e.getMessage(), e);
        }

        Element root = document.getDocumentElement();
        if (root == null || !"metadata".equals(root.getTagName())) {
            throw new IllegalArgumentException("Unexpected Maven Central metadata: missing metadata element");
        }

        NodeList versioningNodes = root.getElementsByTagName("versioning");
        if (versioningNodes.getLength() == 0) {
            throw new IllegalArgumentException("Unexpected Maven Central metadata: missing versioning element");
        }

        NodeList versionsNodes = ((Element) versioningNodes.item(0)).getElementsByTagName("versions");
        if (versionsNodes.getLength() == 0) {
            throw new IllegalArgumentException("Unexpected Maven Central metadata: missing versions element");
        }

        Map<String, VersionInfo> versions = new LinkedHashMap<>();
        NodeList versionNodes = ((Element) versionsNodes.item(0)).getElementsByTagName("version");
        for (int i = 0; i < versionNodes.getLength(); i++) {
            String version = versionNodes.item(i).getTextContent();
            if (version == null || version.isBlank()) {
                continue;
            }

            version = version.trim();
            versions.put(version, metadata.enrich(version, 0L));
        }

        return new ArrayList<>(versions.values());
    }

    public static List<VersionInfo> filterAndSort(List<VersionInfo> versions, String fromVersion, String toVersion,
                                                  boolean ltsOnly, String sort) {
        if (fromVersion != null && !fromVersion.isBlank()) {
            VersionComparator.validate(fromVersion, "from-version");
        }
        if (toVersion != null && !toVersion.isBlank()) {
            VersionComparator.validate(toVersion, "to-version");
        }

        String sortOption = sort == null || sort.isBlank() ? SORT_VERSION : sort.trim().toLowerCase(Locale.ROOT);
        Comparator<VersionInfo> comparator;
        switch (sortOption) {
            case SORT_VERSION -> comparator = Comparator
                    .comparing(VersionInfo::version, VersionComparator.INSTANCE.reversed())
                    .thenComparing(VersionInfo::releaseDate, Comparator.nullsLast(Comparator.reverseOrder()));
            case SORT_DATE -> comparator = Comparator
                    .comparing(VersionInfo::releaseDate, Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(VersionInfo::version, VersionComparator.INSTANCE.reversed());
            default -> throw new IllegalArgumentException(
                    "Unsupported sort option '%s'. Expected 'version' or 'date'".formatted(sort));
        }

        return versions.stream()
                .filter(version -> !ltsOnly || version.lts())
                .filter(version -> fromVersion == null || fromVersion.isBlank()
                        || VersionComparator.compareVersions(version.version(), fromVersion) >= 0)
                .filter(version -> toVersion == null || toVersion.isBlank()
                        || VersionComparator.compareVersions(version.version(), toVersion) <= 0)
                .sorted(comparator)
                .toList();
    }
}
