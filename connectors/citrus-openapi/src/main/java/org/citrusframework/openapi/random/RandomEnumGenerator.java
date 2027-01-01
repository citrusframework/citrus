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

package org.citrusframework.openapi.random;

import java.util.List;

import io.apitomy.datamodels.models.Schema;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.annotation.Nullable;

import static java.util.stream.Collectors.joining;

public class RandomEnumGenerator extends RandomGenerator {

    @Override
    public boolean handles(@Nullable Schema enumSchema) {
        return enumSchema != null && enumSchema.getEnum() != null;
    }

    @Override
    void generateIntoContext(RandomContext randomContext, Schema enumSchema) {
        List<JsonNode> anEnum = enumSchema.getEnum();
        if (anEnum != null) {
            String enumValues = anEnum.stream()
                    .map(value -> "'" + value.asText() + "'")
                    .collect(joining(","));
            randomContext.getRandomModelBuilder().appendSimpleQuoted("citrus:randomEnumValue(%s)".formatted(enumValues));
        }
    }
}
