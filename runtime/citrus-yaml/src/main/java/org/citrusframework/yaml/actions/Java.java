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

package org.citrusframework.yaml.actions;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.citrusframework.TestActionBuilder;
import org.citrusframework.actions.JavaAction;
import org.citrusframework.api.yaml.SchemaProperty;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.ReferenceResolverAware;
import org.citrusframework.util.StringUtils;

public class Java implements TestActionBuilder<JavaAction>, ReferenceResolverAware {

    private String description;
    private String className;
    private String reference;
    private ReferenceResolver referenceResolver;
    private Constructor constructor;
    private Method method;

    @SchemaProperty(advanced = true, description = "Test action description printed when the action is executed.")
    public void setDescription(String value) {
        this.description = value;
    }

    @SchemaProperty(description = "The fully qualified class name of the target class.")
    public void setClassName(String className) {
        this.className = className;
    }

    @SchemaProperty(description = "The reference to the target object in the bean registry.")
    public void setReference(String reference) {
        this.reference = reference;
    }

    @SchemaProperty(description = "The reference to the target object in the bean registry.")
    public void setRef(String reference) {
        this.reference = reference;
    }

    @SchemaProperty(description = "Constructor arguments used to instantiate the target class.")
    public void setConstructor(Constructor constructor) {
        this.constructor = constructor;
    }

    @SchemaProperty(description = "The method to invoke on the target object.")
    public void setMethod(Method method) {
        this.method = method;
    }

    @Override
    public JavaAction build() {
        // Loops build the action once per iteration and the action builder accumulates its arguments
        JavaAction.Builder builder = new JavaAction.Builder();
        builder.description(description);

        if (StringUtils.hasText(className)) {
            builder.className(className);
        }

        if (StringUtils.hasText(reference)) {
            if (referenceResolver == null || !referenceResolver.isResolvable(reference, Object.class)) {
                throw new CitrusRuntimeException(String.format("Unable to resolve Java action reference '%s'", reference));
            }

            builder.instance(referenceResolver.resolve(reference, Object.class));
        }

        if (constructor != null) {
            builder.constructorArgs(constructor.getArguments().stream()
                    .map(Java::resolveArgument)
                    .collect(Collectors.toList()));
        }

        if (method != null) {
            builder.method(method.getName());
            builder.methodArgs(method.getArguments().stream()
                    .map(Java::resolveArgument)
                    .collect(Collectors.toList()));
        }

        return builder.build();
    }

    @Override
    public void setReferenceResolver(ReferenceResolver referenceResolver) {
        this.referenceResolver = referenceResolver;
    }

    private static Object resolveArgument(Argument argument) {
        String type = argument.getType();
        String value = argument.getValue();

        if (!StringUtils.hasText(type) || type.equals("String")) {
            return value;
        } else if (type.equals("String[]")) {
            return value.split(",");
        } else if (type.equals("boolean")) {
            return Boolean.parseBoolean(value);
        } else if (type.equals("int")) {
            return Integer.parseInt(value);
        } else if (type.equals("long")) {
            return Long.parseLong(value);
        } else if (type.equals("double")) {
            return Double.parseDouble(value);
        }

        throw new CitrusRuntimeException(String.format("Found unsupported method argument type: '%s'", type));
    }

    public static class Constructor {

        private final List<Argument> arguments = new ArrayList<>();

        @SchemaProperty(description = "The constructor arguments.")
        public void setArguments(List<Argument> arguments) {
            this.arguments.clear();
            if (arguments != null) {
                this.arguments.addAll(arguments);
            }
        }

        public List<Argument> getArguments() {
            return arguments;
        }
    }

    public static class Method {

        private String name;
        private final List<Argument> arguments = new ArrayList<>();

        @SchemaProperty(required = true, description = "The name of the method to invoke.")
        public void setName(String name) {
            this.name = name;
        }

        public String getName() {
            return name;
        }

        @SchemaProperty(description = "The method arguments.")
        public void setArguments(List<Argument> arguments) {
            this.arguments.clear();
            if (arguments != null) {
                this.arguments.addAll(arguments);
            }
        }

        public List<Argument> getArguments() {
            return arguments;
        }
    }

    public static class Argument {

        private String type;
        private String value;

        @SchemaProperty(description = "The argument type. Supports String, String[], boolean, int, long and double. Defaults to String.")
        public void setType(String type) {
            this.type = type;
        }

        public String getType() {
            return type;
        }

        @SchemaProperty(required = true, description = "The argument value.")
        public void setValue(String value) {
            this.value = value;
        }

        public String getValue() {
            return value;
        }
    }
}
