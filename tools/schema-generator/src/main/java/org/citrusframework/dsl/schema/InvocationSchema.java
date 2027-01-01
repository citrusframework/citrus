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

package org.citrusframework.dsl.schema;

import java.util.HashSet;
import java.util.Set;

import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import org.citrusframework.functions.FunctionInvocation;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** Builds positional metadata only for parameter types that explicitly declare it. */
public final class InvocationSchema {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final SchemaRegistry REGISTRY = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7);

    private InvocationSchema() {
    }

    public static JsonNode from(Class<?> parameters) {
        FunctionInvocation invocation = parameters.getAnnotation(FunctionInvocation.class);
        if (invocation == null) {
            return null;
        }

        ObjectNode result = JSON.createObjectNode();
        ArrayNode arguments = result.putArray("parameters");
        Set<String> names = new HashSet<>();
        boolean optional = false;
        var positions = invocation.value();
        for (int i = 0; i < positions.length; i++) {
            var argument = positions[i];
            String name = argument.name();
            if (name.isBlank() || !names.add(name)) {
                throw new IllegalArgumentException("Blank or duplicate argument name: " + name);
            }
            if (optional && argument.required()) {
                throw new IllegalArgumentException("Required argument follows optional argument: " + name);
            }
            optional = !argument.required();
            if (argument.variadic() && i != positions.length - 1) {
                throw new IllegalArgumentException("Variadic argument must be last: " + name);
            }
            addArgument(arguments.addObject(), argument);
        }
        return result;
    }

    private static void addArgument(ObjectNode entry, FunctionInvocation.Argument argument) {
        String name = argument.name();
        entry.put("name", name).put("required", argument.required());
        if (argument.variadic()) {
            entry.put("variadic", true);
        }
        JsonNode schema = parse(argument.schema(), name);
        if (!REGISTRY.getSchema(SchemaLocation.of(SpecificationVersion.DRAFT_7.getDialectId())).validate(schema).isEmpty()) {
            throw new IllegalArgumentException("Invalid argument schema: " + name);
        }
        if (!argument.defaultJson().isEmpty()) {
            JsonNode value = parse(argument.defaultJson(), name);
            if (argument.required() || !REGISTRY.getSchema(schema).validate(value).isEmpty()) {
                throw new IllegalArgumentException("Invalid default for argument: " + name);
            }
            entry.set("default", value);
        }
        entry.set("schema", schema);
    }

    private static JsonNode parse(String json, String name) {
        try {
            JsonNode node = JSON.readTree(json);
            if (node.isMissingNode()) {
                throw new IllegalArgumentException("Missing JSON for argument: " + name);
            }
            return node;
        } catch (JacksonException e) {
            throw new IllegalArgumentException("Invalid JSON for argument: " + name, e);
        }
    }
}
