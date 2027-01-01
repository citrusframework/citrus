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

package org.citrusframework.openapi.model;

import io.apitomy.datamodels.models.openapi.OpenApiOperation;

/**
 * The {@code OasOperationVisitor} interface defines a visitor pattern for operations on OAS (OpenAPI Specification) path items and operations.
 */
public interface OasOperationVisitor {

    /**
     * Visits an operation. As the data model does not know the path and method of an operation, both are provided.
     *
     * @param path         the path of the path item holding the operation
     * @param method       the lower case http method of the operation
     * @param oasOperation the operation
     */
    void visit(String path, String method, OpenApiOperation oasOperation);
}
