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

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts validated YAML DSL code examples from AsciiDoc documentation pages.
 * <p>
 * Parses {@code [source,yaml...]} fenced blocks from documentation and captures
 * the nearest AsciiDoc section heading as context. Used by both the JBang CLI
 * and the MCP server to provide YAML examples programmatically.
 */
public class CatalogSamples {

    public static final int DEFAULT_MAX_SAMPLES = 3;

    private static final Pattern YAML_BLOCK = Pattern.compile(
            "\\[source,yaml[^]]*]\\s*\\n----\\n(.*?)^----",
            Pattern.DOTALL | Pattern.MULTILINE);

    private static final Pattern SECTION_HEADING = Pattern.compile("^(={2,})\\s+(.+)$", Pattern.MULTILINE);

    private final CitrusCatalogDocs docs;

    public CatalogSamples(CitrusCatalogDocs docs) {
        this.docs = docs;
    }

    /**
     * Extracts YAML DSL examples for a given component kind and name.
     *
     * @param kind       component kind (action, endpoint, container, function, validationMatcher)
     * @param name       component name (e.g., "send", "http", "kafka")
     * @param maxSamples maximum number of samples to return
     * @return list of samples, or empty if no documentation page or YAML blocks found
     */
    public List<Sample> samples(String kind, String name, int maxSamples) {
        DocInfo page;
        try {
            page = docs.getDocsPage(kind, name, null);
        } catch (IOException e) {
            return Collections.emptyList();
        }

        if (page == null) {
            return Collections.emptyList();
        }

        List<Sample> extracted = extractYamlBlocks(page.fileName(), page.adoc());
        int limit = Math.max(1, Math.min(maxSamples, extracted.size()));
        return extracted.subList(0, limit);
    }

    /**
     * Extracts YAML DSL examples for a given component kind and name, using the default limit.
     */
    public List<Sample> samples(String kind, String name) {
        return samples(kind, name, DEFAULT_MAX_SAMPLES);
    }

    /**
     * Extracts all YAML blocks from the given AsciiDoc content.
     */
    static List<Sample> extractYamlBlocks(String source, String adoc) {
        List<Sample> samples = new ArrayList<>();

        List<HeadingPos> headings = findHeadings(adoc);

        Matcher matcher = YAML_BLOCK.matcher(adoc);
        while (matcher.find()) {
            String yaml = matcher.group(1).trim();
            if (yaml.isEmpty()) {
                continue;
            }

            String context = resolveContext(headings, matcher.start());
            samples.add(new Sample(source, context, yaml, false));
        }

        return samples;
    }

    private static List<HeadingPos> findHeadings(String adoc) {
        List<HeadingPos> headings = new ArrayList<>();
        Matcher m = SECTION_HEADING.matcher(adoc);
        while (m.find()) {
            headings.add(new HeadingPos(m.start(), m.group(2).trim()));
        }
        return headings;
    }

    private static String resolveContext(List<HeadingPos> headings, int blockStart) {
        String context = null;
        for (HeadingPos h : headings) {
            if (h.pos > blockStart) {
                break;
            }
            context = h.title;
        }
        return context;
    }

    private record HeadingPos(int pos, String title) {
    }
}
