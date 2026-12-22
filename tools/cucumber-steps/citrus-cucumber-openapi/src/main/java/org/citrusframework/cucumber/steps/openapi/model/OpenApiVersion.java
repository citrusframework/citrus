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

package org.citrusframework.cucumber.steps.openapi.model;

import java.util.Arrays;

import io.apitomy.datamodels.models.openapi.OpenApiDocument;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20Document;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Document;

/**
 * List of supported OpenAPI specification versions and their corresponding model document types.
 */
public enum OpenApiVersion {
    V2("2.0", OpenApi20Document.class),
    V3("3.0", OpenApi30Document.class);

    private final Class<? extends OpenApiDocument> documentType;

    OpenApiVersion(String majorVersion, Class<? extends OpenApiDocument> documentType) {
        this.documentType = documentType;
    }

    static OpenApiVersion fromDocumentType(OpenApiDocument model) {
        return Arrays.stream(values())
            .filter(version -> version.documentType.isInstance(model))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Unable get OpenAPI version from given document type"));
    }
}
