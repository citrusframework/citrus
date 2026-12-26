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

package org.citrusframework.lint.analysis;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import org.citrusframework.lint.catalog.CatalogBundle;
import org.citrusframework.lint.catalog.CatalogLoader;
import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.Expression;
import org.citrusframework.lint.model.Source;
import org.citrusframework.lint.model.Span;
import org.citrusframework.lint.model.ValueNode;
import org.citrusframework.lint.rules.FunctionRules;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExpressionsTest {

    private static final Path PATH = Path.of("test.yaml");

    @Test
    void validatesNestedCallsWithoutEvaluatingThem() throws IOException {
        var loader = getClass().getClassLoader();
        CatalogBundle assets;
        try (var input = loader.getResourceAsStream("META-INF/citrus-lint/version.txt")) {
            assets = CatalogLoader.load(loader, new String(input.readAllBytes(), StandardCharsets.UTF_8).strip());
        }

        assertTrue(check("citrus:randomString(0)", assets).isEmpty());
        assertEquals("function-argument", check("citrus:randomString(-1)", assets).getFirst().rule().id());
        assertEquals("function-argument", check("citrus:randomString(2147483648)", assets).getFirst().rule().id());
        assertEquals("function-arity", check("citrus:randomString()", assets).getFirst().rule().id());
        assertEquals("function-arity", check("citrus:randomString(1,a,b,2,3)", assets).getFirst().rule().id());
        assertTrue(check("citrus:randomString('+1', 'a,b)', arbitrary, -1)", assets).isEmpty());
        assertTrue(check("citrus:average(anything)", assets).isEmpty());
        String nested = "citrus:randomString(citrus:missing('a,b', ${n}))";
        var findings = check(nested, assets);
        assertEquals(List.of("function-unknown"), findings.stream().map(d -> d.rule().id()).toList());
        assertEquals(nested.indexOf("citrus:missing") + 1, findings.getFirst().column());
        assertEquals(List.of("n"), Expressions.variables(value("message", nested))
                .stream().map(Expression.Variable::name).toList());
        assertTrue(Expressions.scan(value("script", nested)).isEmpty());
        assertTrue(Expressions.scan(value("message", "http://host(x) other:call() ${//escaped//}")).isEmpty());
    }

    @Test
    void preservesMappedReadsInsideIncompleteCallsAndSkipsUnknownPrefixes() {
        var text = "citrus:concat(${a}, citrus:average('${b}'), ${c}";
        var span = new Span(PATH, 10, 10 + text.length());
        var reads = Expressions.variables(new ValueNode("value", text, span, span, List.of(), i -> i + 10));
        assertEquals(List.of("a", "b", "c"), reads.stream().map(Expression.Variable::name).toList());
        assertEquals(text.indexOf("${b}") + 10, reads.get(1).span().start());
        assertEquals(reads.get(1).span().start() + 4, reads.get(1).span().end());
        assertTrue(Expressions.scan(value("value", "mycitrus:skip()")).isEmpty());
    }

    @Test
    void ignoresFunctionInsideEscapedPlaceholder() {
        assertTrue(Expressions.scan(value("message", "${//citrus:missing()//}")).isEmpty());
    }

    @Test
    void checksEveryVariadicLiteral() throws IOException {
        var loader = new ClassLoader(getClass().getClassLoader()) {
            @Override
            public InputStream getResourceAsStream(String name) {
                if (name.endsWith("/citrus-catalog-aggregate-functions.json")) {
                    return new ByteArrayInputStream("""
                            {"sum":{"name":"sum","kind":"testFunction","invocation":{"parameters":[
                              {"name":"label","required":true,"schema":{"type":"string"}},
                              {"name":"numbers","required":true,"variadic":true,"schema":{"type":"integer","minimum":0}}
                            ]}}}
                            """.getBytes(StandardCharsets.UTF_8));
                }
                return super.getResourceAsStream(name);
            }
        };
        CatalogBundle assets;
        try (var input = loader.getResourceAsStream("META-INF/citrus-lint/version.txt")) {
            assets = CatalogLoader.load(loader, new String(input.readAllBytes(), StandardCharsets.UTF_8).strip());
        }
        assertEquals("function-arity", check("citrus:sum(label)", assets).getFirst().rule().id());
        assertTrue(check("citrus:sum(label, 1, 2, ${n}, 3)", assets).isEmpty());
        assertEquals(List.of("function-argument", "function-argument"),
                check("citrus:sum(label, 1, -2, invalid)", assets).stream().map(d -> d.rule().id()).toList());
    }

    private List<Diagnostic> check(String text, CatalogBundle assets) {
        var rules = new FunctionRules(new Source(PATH, Source.Format.YAML, text));
        return rules.check(Expressions.scan(value("message", text)).getFirst(), assets);
    }

    private ValueNode value(String key, String text) {
        var span = new Span(PATH, 0, text.length());
        return new ValueNode(key, text, span, span, List.of(), i -> i);
    }
}
