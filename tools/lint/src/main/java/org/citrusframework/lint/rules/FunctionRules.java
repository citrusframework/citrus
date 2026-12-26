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

package org.citrusframework.lint.rules;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import org.citrusframework.lint.catalog.CatalogBundle;
import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.Expression;
import org.citrusframework.lint.model.Source;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.IntNode;
import tools.jackson.databind.node.StringNode;

public final class FunctionRules {
    private static final SchemaRegistry REGISTRY = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7,
            builder -> builder.schemaLoader(loader -> loader.fetchRemoteResources(false)));

    private final Source source;
    private final Map<JsonNode, Schema> schemas = new HashMap<>();
    private CatalogBundle loaded;
    private JsonNode functions;

    public FunctionRules(Source source) {
        this.source = source;
    }

    public List<Diagnostic> check(Expression expression, CatalogBundle assets) {
        var findings = new ArrayList<Diagnostic>();
        var pending = new ArrayDeque<Expression>();
        pending.push(expression);
        while (!pending.isEmpty()) {
            var next = pending.pop();
            if (next instanceof Expression.Call call) {
                if (loaded != assets) {
                    try {
                        functions = assets.entries("functions");
                        loaded = assets;
                    } catch (IOException e) {
                        return List.of(Diagnostic.at(Rule.LINT_CATALOG, source.path(), e.getMessage()));
                    }
                }
                checkCall(call, findings);
            }
            next.children().reversed().forEach(pending::push);
        }
        return List.copyOf(findings);
    }

    private void checkCall(Expression.Call call, List<Diagnostic> findings) {
        var entry = functions.get(call.name());
        if (entry == null) {
            findings.add(Diagnostic.at(Rule.FUNCTION_UNKNOWN, source, call.span(), "Unknown function citrus:" + call.name()));
            return;
        }
        var parameters = entry.path("invocation").path("parameters");
        if (!parameters.isArray()) {
            return;
        }
        int minimum = 0;
        for (var parameter : parameters) {
            if (parameter.path("required").asBoolean()) {
                minimum++;
            }
        }
        int count = call.arguments().size();
        int last = parameters.size() - 1;
        boolean variadic = last >= 0 && parameters.get(last).path("variadic").asBoolean(false);
        if (count < minimum || (!variadic && count > parameters.size())) {
            String expected = variadic ? "at least " + minimum : minimum + " to " + parameters.size();
            findings.add(Diagnostic.at(Rule.FUNCTION_ARITY, source, call.span(),
                    "citrus:%s expects %s arguments, got %d".formatted(call.name(), expected, count)));
            return;
        }
        for (int i = 0; i < count; i++) {
            var parameter = parameters.get(Math.min(i, last));
            if (call.arguments().get(i) instanceof Expression.Literal literal &&
                    !valid(parameter.path("schema"), literal.text())) {
                findings.add(Diagnostic.at(Rule.FUNCTION_ARGUMENT, source, literal.span(),
                        "Invalid argument '%s' for citrus:%s".formatted(parameter.path("name").asString(), call.name())));
            }
        }
    }

    private boolean valid(JsonNode schema, String text) {
        JsonNode instance;
        try {
            instance = "integer".equals(schema.path("type").asString())
                    ? IntNode.valueOf(Integer.parseInt(text)) : StringNode.valueOf(text);
        } catch (NumberFormatException e) {
            return false;
        }
        return schemas.computeIfAbsent(schema, REGISTRY::getSchema).validate(instance).isEmpty();
    }
}
