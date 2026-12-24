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

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.citrusframework.lint.LintRequest;

/** Immutable symbol snapshot. An invalid producer makes just its own symbol opaque. */
public final class State {
    public enum Status { ABSENT, OPAQUE, POSSIBLE, DEFINITE }

    record Symbol(String name, boolean endpoint) { }

    private final Map<Symbol, Status> bindings;
    private final List<Pattern> allowances;

    private State(Map<Symbol, Status> bindings, List<Pattern> allowances) {
        this.bindings = bindings;
        this.allowances = allowances;
    }

    public static State seed(LintRequest request) {
        if (request.externalVariables().stream().anyMatch(String::isBlank)
                || request.externalEndpoints().stream().anyMatch(String::isBlank)) {
            throw new IllegalArgumentException("External symbol allowances must not be blank");
        }
        var bindings = new HashMap<Symbol, Status>();
        request.externalVariables().forEach(name -> bindings.put(new Symbol(name, false), Status.DEFINITE));
        var allowances = request.externalEndpoints().stream()
                .map(name -> Pattern.compile(Pattern.quote(name).replace("*", "\\E.*\\Q"), Pattern.DOTALL))
                .toList();
        return new State(bindings, allowances);
    }

    public Status status(String name, boolean endpoint) {
        if (endpoint && allowances.stream().anyMatch(pattern -> pattern.matcher(name).matches())) {
            return Status.DEFINITE;
        }
        return bindings.getOrDefault(new Symbol(name, endpoint), Status.ABSENT);
    }

    public State define(String name, boolean endpoint) {
        return with(new Symbol(name, endpoint), Status.DEFINITE);
    }

    State with(Symbol symbol, Status status) {
        if (status(symbol.name(), symbol.endpoint()) == status) {
            return this;
        }
        var copy = new HashMap<>(bindings);
        if (status == Status.ABSENT) {
            copy.remove(symbol);
        } else {
            copy.put(symbol, status);
        }
        return new State(copy, allowances);
    }

    public State withEndpointsFrom(State other) {
        var copy = new HashMap<>(bindings);
        copy.keySet().removeIf(Symbol::endpoint);
        other.bindings.forEach((key, value) -> {
            if (key.endpoint()) {
                copy.put(key, value);
            }
        });
        return new State(copy, allowances);
    }

    /** Alternative paths can guarantee a binding only when every path guarantees it. */
    public static State merge(List<State> paths) {
        var combined = join(paths);
        combined.bindings.replaceAll((key, value) -> {
            if (value == Status.DEFINITE && paths.stream().anyMatch(path -> path.bindings.get(key) != Status.DEFINITE)) {
                return Status.POSSIBLE;
            }
            return value;
        });
        return combined;
    }

    /** A blocking join completes every path, so a single guaranteed write suffices. */
    static State join(List<State> paths) {
        var bindings = new HashMap<Symbol, Status>();
        for (State path : paths) {
            path.bindings.forEach((key, value) -> bindings.merge(key, value,
                    (left, right) -> left.compareTo(right) >= 0 ? left : right));
        }
        return new State(bindings, paths.getFirst().allowances);
    }
}
