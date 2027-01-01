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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CatalogSamplesTest {

    @Test
    void shouldExtractYamlBlocksFromAdoc() {
        String adoc = """
                == Send

                Some description.

                === Send message body

                .YAML
                [source,yaml,indent=0,role="secondary"]
                ----
                name: SendTest
                actions:
                  - send:
                      endpoint: "myEndpoint"
                ----

                === Send with headers

                .YAML
                [source,yaml,indent=0,role="secondary"]
                ----
                name: HeaderTest
                actions:
                  - send:
                      endpoint: "myEndpoint"
                      message:
                        headers:
                          Operation: "sayHello"
                ----
                """;

        List<Sample> samples = CatalogSamples.extractYamlBlocks("actions-send.adoc", adoc);

        assertEquals(2, samples.size());

        Sample first = samples.get(0);
        assertEquals("actions-send.adoc", first.source());
        assertEquals("Send message body", first.context());
        assertTrue(first.yaml().contains("SendTest"));
        assertFalse(first.generated());

        Sample second = samples.get(1);
        assertEquals("Send with headers", second.context());
        assertTrue(second.yaml().contains("HeaderTest"));
    }

    @Test
    void shouldHandleYamlBlockWithoutRole() {
        String adoc = """
                == Test

                [source,yaml,indent=0]
                ----
                name: SimpleTest
                actions:
                  - echo:
                      message: "Hello"
                ----
                """;

        List<Sample> samples = CatalogSamples.extractYamlBlocks("test.adoc", adoc);

        assertEquals(1, samples.size());
        assertEquals("Test", samples.get(0).context());
        assertTrue(samples.get(0).yaml().contains("SimpleTest"));
    }

    @Test
    void shouldHandleBareYamlBlock() {
        String adoc = """
                == Overview

                [source,yaml]
                ----
                name: BareTest
                ----
                """;

        List<Sample> samples = CatalogSamples.extractYamlBlocks("test.adoc", adoc);

        assertEquals(1, samples.size());
        assertTrue(samples.get(0).yaml().contains("BareTest"));
    }

    @Test
    void shouldReturnEmptyForNoYamlBlocks() {
        String adoc = """
                == Send

                This page has no YAML examples.

                .Java
                [source,java]
                ----
                System.out.println("Hello");
                ----
                """;

        List<Sample> samples = CatalogSamples.extractYamlBlocks("actions-send.adoc", adoc);

        assertTrue(samples.isEmpty());
    }

    @Test
    void shouldSkipEmptyYamlBlocks() {
        String adoc = """
                == Test

                [source,yaml]
                ----
                ----

                [source,yaml]
                ----
                name: RealTest
                ----
                """;

        List<Sample> samples = CatalogSamples.extractYamlBlocks("test.adoc", adoc);

        assertEquals(1, samples.size());
        assertTrue(samples.get(0).yaml().contains("RealTest"));
    }

    @Test
    void shouldUseTopLevelHeadingWhenNoSubsection() {
        String adoc = """
                == Echo

                .YAML
                [source,yaml,indent=0,role="primary"]
                ----
                name: EchoTest
                actions:
                  - echo:
                      message: "Hello"
                ----
                """;

        List<Sample> samples = CatalogSamples.extractYamlBlocks("actions-echo.adoc", adoc);

        assertEquals(1, samples.size());
        assertEquals("Echo", samples.get(0).context());
    }

    @Test
    void shouldLimitExtractedSamples() {
        String adoc = """
                == Test

                [source,yaml,indent=0]
                ----
                name: First
                ----

                [source,yaml,indent=0]
                ----
                name: Second
                ----

                [source,yaml,indent=0]
                ----
                name: Third
                ----
                """;

        List<Sample> all = CatalogSamples.extractYamlBlocks("test.adoc", adoc);
        assertEquals(3, all.size());

        CitrusCatalogDocs docs = new CitrusCatalogDocs() {
            @Override
            public DocInfo getDocsPage(String kind, String searchKey, String version) {
                return new DocInfo("test.adoc", version, adoc);
            }
        };

        CatalogSamples catalogSamples = new CatalogSamples(docs);
        List<Sample> limited = catalogSamples.samples("action", "test", 2);
        assertEquals(2, limited.size());
        assertTrue(limited.get(0).yaml().contains("First"));
        assertTrue(limited.get(1).yaml().contains("Second"));
    }
}
