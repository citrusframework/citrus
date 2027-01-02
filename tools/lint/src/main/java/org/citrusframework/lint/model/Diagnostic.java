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

package org.citrusframework.lint.model;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import org.citrusframework.lint.rules.Rule;
import org.citrusframework.lint.rules.RuleDescriptor;

public record Diagnostic(RuleDescriptor rule, Location location, String message, Optional<String> hint,
                         List<Location> related) {
    public record Location(Span span, Source.Position start, Source.Position end) { }

    public Diagnostic {
        related = List.copyOf(related);
    }

    public static Diagnostic at(RuleDescriptor rule, Source source, int start, int end, String message) {
        return at(rule, source, new Span(source.path(), start, end), message);
    }

    public static Diagnostic at(RuleDescriptor rule, Source source, Span span, String message) {
        return at(rule, source.locate(span), message);
    }

    public static Diagnostic at(RuleDescriptor rule, Path path, String message) {
        var origin = new Source.Position(1, 1);
        return at(rule, new Location(new Span(path, 0, 0), origin, origin), message);
    }

    public static Diagnostic at(RuleDescriptor rule, Location location, String message) {
        return new Diagnostic(rule, location, message, Optional.empty(), List.of());
    }

    public Diagnostic withHint(String value) {
        return new Diagnostic(rule, location, message, Optional.of(value), related);
    }

    public Diagnostic withRelated(Location... locations) {
        return new Diagnostic(rule, location, message, hint, List.of(locations));
    }

    public Rule.Severity severity() {
        return rule.severity();
    }

    public Span span() {
        return location.span();
    }

    public Path path() {
        return span().path();
    }

    public int line() {
        return location.start().line();
    }

    public int column() {
        return location.start().column();
    }
}
