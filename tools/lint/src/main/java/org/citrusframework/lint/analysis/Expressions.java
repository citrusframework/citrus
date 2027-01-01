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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.citrusframework.lint.model.Expression;
import org.citrusframework.lint.model.Span;
import org.citrusframework.lint.model.ValueNode;

public final class Expressions {
    private static final Pattern SEGMENT = Pattern.compile("\\.(?:xpath|jsonPath)\\(");
    private static final Pattern CALL = Pattern.compile("citrus:([a-zA-Z_][a-zA-Z_0-9.-]*)\\(");

    private Expressions() {
    }

    public static List<Expression.Variable> variables(ValueNode value) {
        var reads = new ArrayList<Expression.Variable>();
        var pending = new ArrayDeque<>(scan(value));
        while (!pending.isEmpty()) {
            var expression = pending.removeFirst();
            if (expression instanceof Expression.Variable variable) {
                reads.add(variable);
            }
            expression.children().reversed().forEach(pending::addFirst);
        }
        return List.copyOf(reads);
    }

    public static List<Expression> scan(ValueNode value) {
        if ("script".equals(value.key())) {
            return List.of();
        }
        var text = value.text();
        var calls = new ArrayDeque<Frame>();
        var result = new ArrayList<Expression>();
        var call = CALL.matcher(text);
        for (int i = 0; i < text.length(); i++) {
            var current = calls.peek();
            var parts = current == null ? result : current.parts;
            char ch = text.charAt(i);
            if (ch == '$' && text.startsWith("${", i)) {
                if (text.startsWith("//", i + 2)) {
                    int escapedEnd = text.indexOf("//}", i + 4);
                    if (escapedEnd >= 0) {
                        i = escapedEnd + 2;
                        continue;
                    }
                }
                int end = i + 2;
                while (end < text.length() && text.charAt(end) != '}' && !text.startsWith("${", end)) {
                    end++;
                }
                if (end > i + 2 && end < text.length() && text.charAt(end) == '}') {
                    var name = text.substring(i + 2, end);
                    if (name.contains("citrus:")) {
                        continue;
                    }
                    var segment = SEGMENT.matcher(name);
                    if (name.endsWith(")") && segment.find() && segment.start() > 0) {
                        name = name.substring(0, segment.start());
                    }
                    parts.add(new Expression.Variable(name, span(value, i, end + 1)));
                    i = end;
                }
            } else if (ch == 'c' && (i == 0 || !Character.isJavaIdentifierPart(text.charAt(i - 1)))
                    && call.region(i, text.length()).lookingAt()) {
                calls.push(new Frame(call.group(1), i, call.end()));
                i = call.end() - 1;
            } else if (current != null) {
                if (ch == '\'' && (i == 0 || text.charAt(i - 1) != '\\')) {
                    current.quoted = !current.quoted;
                } else if (!current.quoted) {
                    if (ch == '(') {
                        current.depth++;
                    } else if (ch == ')' && current.depth-- == 0) {
                        current.finishArgument(value, i);
                        calls.pop();
                        var parent = calls.isEmpty() ? result : calls.peek().parts;
                        parent.add(new Expression.Call(current.name, current.arguments, span(value, current.start, i + 1)));
                    } else if (ch == ',' && current.depth == 0) {
                        current.finishArgument(value, i);
                    }
                }
            }
        }
        // Preserve valid inner expressions even if an enclosing call never closes.
        for (var frame : calls.reversed()) {
            frame.arguments.forEach(argument -> result.addAll(argument.children()));
            result.addAll(frame.parts);
        }
        return List.copyOf(result);
    }

    private static Span span(ValueNode value, int start, int end) {
        return new Span(value.span().path(), value.offset(start), value.offset(end));
    }

    private static final class Frame {
        private final String name;
        private final int start;
        private final List<Expression> arguments = new ArrayList<>();
        private final List<Expression> parts = new ArrayList<>();
        private int argumentStart;
        private int depth;
        private boolean quoted;

        Frame(String name, int start, int argumentStart) {
            this.name = name;
            this.start = start;
            this.argumentStart = argumentStart;
        }

        void finishArgument(ValueNode value, int end) {
            int from = argumentStart;
            argumentStart = end + 1;
            if (from == end) {
                return;
            }
            String text = value.text();
            while (from < end && text.charAt(from) <= ' ') {
                from++;
            }
            while (end > from && text.charAt(end - 1) <= ' ') {
                end--;
            }
            var location = span(value, from, end);
            if (parts.isEmpty()) {
                boolean quotedLiteral = end - from >= 2 && text.charAt(from) == '\'' && text.charAt(end - 1) == '\'';
                var literal = quotedLiteral ? text.substring(from + 1, end - 1) : text.substring(from, end);
                arguments.add(new Expression.Literal(literal, location));
            } else {
                arguments.add(new Expression.Dynamic(parts, location));
                parts.clear();
            }
        }
    }
}
