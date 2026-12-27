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

package org.citrusframework.lint.schema;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.networknt.schema.path.NodePath;
import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.Source;
import org.citrusframework.lint.parser.MarkedNode;
import org.citrusframework.lint.parser.YamlSpelling;
import org.citrusframework.lint.rules.Rule;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;

/** Schema-guided YAML conversion. JSON pointers are always mapped to original YAML nodes. */
final class SourceMap {
    private static final JsonNodeFactory JSON = JsonNodeFactory.instance;
    private final Map<String, MarkedNode> marks = new HashMap<>();
    private final Source source;
    private final JsonNode schema;
    private final List<Diagnostic> issues;

    SourceMap(Source source, JsonNode schema, List<Diagnostic> issues) {
        this.source = source;
        this.schema = schema;
        this.issues = issues;
    }

    MarkedNode lookup(NodePath location, String property) {
        String path = "";
        for (int i = 0; i < location.getNameCount(); i++) {
            path = child(path, location.getElement(i).toString());
        }
        if (property != null && marks.containsKey(child(path, property))) {
            return marks.get(child(path, property));
        }
        while (!marks.containsKey(path)) {
            path = path.substring(0, path.lastIndexOf('/'));
        }
        return marks.get(path);
    }

    private static String child(String path, String key) {
        return path + "/" + key.replace("~", "~0").replace("/", "~1");
    }

    JsonNode convert(MarkedNode root) {
        return convert(root, schema, "");
    }

    private JsonNode convert(MarkedNode node, JsonNode shape, String path) {
        marks.put(path, node);
        JsonNode resolved = resolve(shape);
        if (node.kind() == MarkedNode.Kind.SCALAR) {
            return scalar(node, resolved);
        }
        JsonNode array = resolved;
        for (var variant : resolved.path("oneOf")) {
            if (variant.has("items")) {
                array = variant;
                break;
            }
        }
        if (node.kind() == MarkedNode.Kind.SEQUENCE) {
            var items = JSON.arrayNode();
            for (var item : node.items()) {
                items.add(convert(item, array.path("items"), path + "/" + items.size()));
            }
            return items;
        }
        if (array != resolved && node.fields().stream().allMatch(field -> field.kind() == MarkedNode.Kind.SCALAR)) {
            var items = JSON.arrayNode();
            for (var field : node.fields()) {
                String entry = path + "/" + items.size();
                marks.put(entry, field);
                marks.put(entry + "/name", field);
                marks.put(entry + "/value", field);
                items.addObject().put("name", field.name()).put("value", field.text());
            }
            return items;
        }
        var object = JSON.objectNode();
        var properties = resolved.path("properties");
        for (var field : node.fields()) {
            String alias = YamlSpelling.property(field.name());
            String key = properties.has(alias) ? alias : field.name();
            if (object.has(key)) {
                issues.add(Diagnostic.at(Rule.DSL_SCHEMA_ERROR, source, field.keySpan(),
                        "Conflicting spellings for '" + key + "'"));
                continue;
            }
            object.set(key, convert(field, property(resolved, key), child(path, key)));
        }
        return object;
    }

    // Citrus keeps a metadata placeholder at the top level for each alternative.
    // The branch requiring this property carries its actual object schema.
    private static JsonNode property(JsonNode shape, String key) {
        var direct = shape.path("properties").path(key);
        if (direct.has("type") || direct.has("$ref") || direct.has("allOf") || direct.has("oneOf")) {
            return direct;
        }
        for (String keyword : List.of("anyOf", "oneOf")) {
            for (var branch : shape.path(keyword)) {
                if (branch.has("required") && branch.path("required").valueStream()
                        .noneMatch(name -> key.equals(name.stringValue()))) {
                    continue;
                }
                var candidate = property(branch, key);
                if (candidate.isObject() && !candidate.isEmpty()) {
                    return candidate;
                }
            }
        }
        return direct.isMissingNode() ? shape.path("additionalProperties") : direct;
    }

    private JsonNode resolve(JsonNode shape) {
        JsonNode reference = shape.has("$ref") ? shape : shape.path("allOf").path(0);
        if (reference.has("$ref")) {
            return schema.at(reference.path("$ref").stringValue().substring(1));
        }
        return shape;
    }

    private static JsonNode scalar(MarkedNode node, JsonNode shape) {
        String text = node.text();
        if (node.tag().endsWith(":null")) {
            return JSON.nullNode();
        }
        String type = shape.path("type").asString("");
        if ("boolean".equals(type) && ("true".equalsIgnoreCase(text) || "false".equalsIgnoreCase(text))) {
            return JSON.booleanNode(Boolean.parseBoolean(text));
        }
        if ("integer".equals(type) && node.tag().endsWith(":str") && text.matches("[+-]?[0-9]+")) {
            return JSON.numberNode(new BigDecimal(text));
        }
        if (!"string".equals(type)) {
            if (node.tag().endsWith(":bool")) {
                return JSON.booleanNode(YamlSpelling.booleanValue(text));
            }
            if (node.tag().endsWith(":int") || node.tag().endsWith(":float")) {
                try {
                    return JSON.numberNode(new BigDecimal(text.replace("_", "")));
                } catch (NumberFormatException ignored) {
                    // Keep non-JSON numeric spellings as text for schema checks.
                }
            }
        }
        return JSON.stringNode(text);
    }
}
