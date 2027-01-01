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

import java.util.List;

/** An expression or argument in the original document. */
public sealed interface Expression {
    Span span();

    default List<Expression> children() {
        return List.of();
    }

    record Variable(String name, Span span) implements Expression { }

    record Literal(String text, Span span) implements Expression { }

    record Dynamic(List<Expression> children, Span span) implements Expression {
        public Dynamic {
            children = List.copyOf(children);
        }
    }

    record Call(String name, List<Expression> arguments, Span span) implements Expression {
        public Call {
            arguments = List.copyOf(arguments);
        }

        @Override
        public List<Expression> children() {
            return arguments;
        }
    }
}
