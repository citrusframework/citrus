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

package org.citrusframework.openapi.model.v31;

import com.fasterxml.jackson.databind.JsonNode;
import org.citrusframework.openapi.OpenApiSupport;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class Oas31DocumentNormalizerTest {

    @Test
    void shouldDetectOpenApi31() throws Exception {
        assertThat(Oas31DocumentNormalizer.isOpenApi31(read("{\"openapi\": \"3.1.0\"}"))).isTrue();
        assertThat(Oas31DocumentNormalizer.isOpenApi31(read("{\"openapi\": \"3.0.3\"}"))).isFalse();
        assertThat(Oas31DocumentNormalizer.isOpenApi31(read("{\"swagger\": \"2.0\"}"))).isFalse();
    }

    @Test
    void shouldNormalizeTypeArrays() throws Exception {
        JsonNode schemas = normalizeSchemas("""
            {
              "nullableString": { "type": ["string", "null"] },
              "multiType": { "type": ["integer", "string"] },
              "onlyNull": { "type": ["null"] },
              "plain": { "type": "string" }
            }""");

        assertThat(schemas.get("nullableString").toString()).isEqualTo("{\"type\":\"string\",\"nullable\":true}");
        assertThat(schemas.get("multiType").toString()).isEqualTo("{\"type\":\"integer\"}");
        assertThat(schemas.get("onlyNull").toString()).isEqualTo("{\"nullable\":true}");
        assertThat(schemas.get("plain").toString()).isEqualTo("{\"type\":\"string\"}");
    }

    @Test
    void shouldNormalizeConst() throws Exception {
        JsonNode schemas = normalizeSchemas("""
            {
              "const": { "const": "pet" },
              "constWithEnum": { "const": "a", "enum": ["a", "b"] }
            }""");

        assertThat(schemas.get("const").toString()).isEqualTo("{\"enum\":[\"pet\"]}");
        assertThat(schemas.get("constWithEnum").toString()).isEqualTo("{\"enum\":[\"a\",\"b\"]}");
    }

    @Test
    void shouldNormalizeExclusiveBounds() throws Exception {
        JsonNode schemas = normalizeSchemas("""
            {
              "exclusiveMin": { "type": "integer", "exclusiveMinimum": 0 },
              "exclusiveMax": { "type": "integer", "exclusiveMaximum": 10 },
              "stricterMinimum": { "type": "integer", "minimum": 5, "exclusiveMinimum": 0 },
              "stricterExclusiveMinimum": { "type": "integer", "minimum": 0, "exclusiveMinimum": 5 },
              "stricterMaximum": { "type": "integer", "maximum": 5, "exclusiveMaximum": 10 },
              "booleanExclusive": { "type": "integer", "minimum": 0, "exclusiveMinimum": true }
            }""");

        assertThat(schemas.get("exclusiveMin").toString())
            .isEqualTo("{\"type\":\"integer\",\"exclusiveMinimum\":true,\"minimum\":0}");
        assertThat(schemas.get("exclusiveMax").toString())
            .isEqualTo("{\"type\":\"integer\",\"exclusiveMaximum\":true,\"maximum\":10}");
        assertThat(schemas.get("stricterMinimum").toString()).isEqualTo("{\"type\":\"integer\",\"minimum\":5}");
        assertThat(schemas.get("stricterExclusiveMinimum").toString())
            .isEqualTo("{\"type\":\"integer\",\"minimum\":5,\"exclusiveMinimum\":true}");
        assertThat(schemas.get("stricterMaximum").toString()).isEqualTo("{\"type\":\"integer\",\"maximum\":5}");
        assertThat(schemas.get("booleanExclusive").toString())
            .isEqualTo("{\"type\":\"integer\",\"minimum\":0,\"exclusiveMinimum\":true}");
    }

    @Test
    void shouldNormalizeNestedSchemas() throws Exception {
        JsonNode schemas = normalizeSchemas("""
            {
              "Pet": {
                "type": "object",
                "properties": {
                  "const": { "type": ["string", "null"] },
                  "tags": { "type": "array", "items": { "type": ["string", "null"] } },
                  "kind": { "anyOf": [ { "const": "dog" }, { "const": "cat" } ] }
                },
                "additionalProperties": { "type": ["integer", "null"] }
              }
            }""");

        JsonNode pet = schemas.get("Pet");
        assertThat(pet.at("/properties/const").toString()).isEqualTo("{\"type\":\"string\",\"nullable\":true}");
        assertThat(pet.at("/properties/tags/items").toString()).isEqualTo("{\"type\":\"string\",\"nullable\":true}");
        assertThat(pet.at("/properties/kind/anyOf").toString()).isEqualTo("[{\"enum\":[\"dog\"]},{\"enum\":[\"cat\"]}]");
        assertThat(pet.at("/additionalProperties").toString()).isEqualTo("{\"type\":\"integer\",\"nullable\":true}");
    }

    @Test
    void shouldNormalizeInlineSchemasAndKeepExamplesAndExtensions() throws Exception {
        JsonNode document = read("""
            {
              "openapi": "3.1.0",
              "paths": {
                "/pet/{id}": {
                  "get": {
                    "parameters": [ { "name": "id", "in": "path", "schema": { "type": ["integer", "null"] } } ],
                    "responses": {
                      "200": {
                        "content": {
                          "application/json": {
                            "schema": { "const": "pet" },
                            "example": { "schema": { "const": "unchanged" } },
                            "examples": { "a": { "value": { "type": ["unchanged"] } } }
                          }
                        }
                      }
                    },
                    "x-custom": { "schema": { "const": "unchanged" } }
                  }
                }
              }
            }""");

        Oas31DocumentNormalizer.normalize(document);

        JsonNode get = document.at("/paths/~1pet~1{id}/get");
        assertThat(get.at("/parameters/0/schema").toString()).isEqualTo("{\"type\":\"integer\",\"nullable\":true}");
        JsonNode mediaType = get.at("/responses/200/content/application~1json");
        assertThat(mediaType.get("schema").toString()).isEqualTo("{\"enum\":[\"pet\"]}");
        assertThat(mediaType.get("example").toString()).isEqualTo("{\"schema\":{\"const\":\"unchanged\"}}");
        assertThat(mediaType.at("/examples/a/value").toString()).isEqualTo("{\"type\":[\"unchanged\"]}");
        assertThat(get.get("x-custom").toString()).isEqualTo("{\"schema\":{\"const\":\"unchanged\"}}");
    }

    private static JsonNode normalizeSchemas(String schemas) throws Exception {
        JsonNode document = read("{\"openapi\": \"3.1.0\", \"components\": {\"schemas\": " + schemas + "}}");
        Oas31DocumentNormalizer.normalize(document);
        return document.at("/components/schemas");
    }

    private static JsonNode read(String json) throws Exception {
        return OpenApiSupport.json().readTree(json);
    }
}
