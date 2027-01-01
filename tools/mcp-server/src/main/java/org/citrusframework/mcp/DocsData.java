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

package org.citrusframework.mcp;

import java.io.IOException;
import java.util.List;

import jakarta.enterprise.context.ApplicationScoped;
import org.citrusframework.catalog.CitrusCatalogDocs;
import org.citrusframework.catalog.DocInfo;

/**
 * CDI wrapper around {@link CitrusCatalogDocs} for use in the Quarkus MCP server.
 */
@ApplicationScoped
public class DocsData {

    private final CitrusCatalogDocs docs = new CitrusCatalogDocs();

    public CitrusCatalogDocs getDocs() {
        return docs;
    }

    public List<String> getDocsIndex(String version) throws IOException {
        return docs.getDocsIndex(version);
    }

    public DocInfo getDocsPage(String kind, String searchKey, String version) throws IOException {
        return docs.getDocsPage(kind, searchKey, version);
    }

    public List<String> getBestPractices() {
        return docs.getBestPractices();
    }
}
