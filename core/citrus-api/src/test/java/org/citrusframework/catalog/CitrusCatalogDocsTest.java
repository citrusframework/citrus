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

package org.citrusframework.catalog;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CitrusCatalogDocsTest {

    @Test
    void parsesDocsIndexWithLfLineEndings() {
        List<String> docs = CitrusCatalogDocs.parseDocsIndex("index.adoc\nendpoint-http.adoc");

        assertThat(docs).containsExactly("index.adoc", "endpoint-http.adoc");
        assertThat(docs).allMatch(fileName -> !fileName.contains("\r"));
    }

    @Test
    void parsesDocsIndexWithCrlfLineEndings() {
        List<String> docs = CitrusCatalogDocs.parseDocsIndex("index.adoc\r\nendpoint-http.adoc\r\n");

        assertThat(docs).containsExactly("index.adoc", "endpoint-http.adoc");
        assertThat(docs).allMatch(fileName -> !fileName.contains("\r"));
    }

    @Test
    void dropsBlankLinesFromDocsIndex() {
        List<String> docs = CitrusCatalogDocs.parseDocsIndex("index.adoc\n\n");

        assertThat(docs).containsExactly("index.adoc");
    }

    @Test
    void parsesDocsIndexWithCrlfLineEndingsWithoutTrailingNewline() {
        List<String> docs = CitrusCatalogDocs.parseDocsIndex("index.adoc\r\nendpoint-http.adoc");

        assertThat(docs).containsExactly("index.adoc", "endpoint-http.adoc");
        assertThat(docs).allMatch(fileName -> !fileName.contains("\r"));
    }

    @Test
    void dropsBlankTrailingLinesFromCrlfDocsIndex() {
        List<String> docs = CitrusCatalogDocs.parseDocsIndex("index.adoc\r\n   \r\n\r\n");

        assertThat(docs).containsExactly("index.adoc");
    }
}
