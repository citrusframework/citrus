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

package org.citrusframework.api.yaml;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Schema type annotation allows to add constraints such as one of, all of.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface SchemaType {

    /**
     * Custom definition name for the generated JSON schema. When set, overrides the default
     * class-name-based definition key (e.g. disambiguates collisions like Expression-1/Expression-2).
     */
    String name() default "";

    /**
     * Citrus module information.
     */
    String module() default "";

    /**
     * Description of the schema type.
     */
    String description() default "";

    /**
     * Declare one of association of multiple properties.
     */
    String[] oneOf() default {};

    /**
     * Enum classes implementing {@link TestVariable} that describe the test variables
     * automatically set on the test context by this action.
     */
    Class<? extends TestVariable>[] testVariables() default {};
}
