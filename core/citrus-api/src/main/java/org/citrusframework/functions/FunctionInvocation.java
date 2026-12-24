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

package org.citrusframework.functions;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.TYPE;

/**
 * Describes parameters in the order accepted by a function's configure method.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(TYPE)
public @interface FunctionInvocation {

    Argument[] value();

    @Retention(RetentionPolicy.RUNTIME)
    @Target({})
    @interface Argument {
        String name();

        boolean required() default false;

        /** Draft-07 JSON Schema for the converted literal. */
        String schema();

        /** JSON value for an omitted argument, or empty if unspecified. */
        String defaultJson() default "";

        /** Only the last argument may repeat. */
        boolean variadic() default false;
    }
}
