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

package org.citrusframework.base.functions.core;

import java.util.List;
import java.util.Optional;

import org.citrusframework.api.yaml.SchemaProperty;
import org.citrusframework.api.yaml.SchemaType;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.exceptions.InvalidFunctionUsageException;
import org.citrusframework.functions.ParameterizedFunction;

/**
 * Function resolves the value of an environment variable at test runtime.
 * In case the environment variable is not set an optional default value is used as fallback.
 * When neither the environment variable nor a default value is given the function fails with an error.
 *
 * @since 5.2.0
 */
@SchemaType(description = "Resolves an environment variable, with an optional default when the variable is not set.")
public class EnvironmentVariableFunction implements ParameterizedFunction<EnvironmentVariableFunction.Parameters> {

    @Override
    public String execute(Parameters params, TestContext context) {
        String propertyName = params.getPropertyName();

        final Optional<String> defaultValue = Optional.ofNullable(params.getDefaultValue());
        return Optional.ofNullable(System.getenv(propertyName))
                .orElseGet(() -> defaultValue.orElseThrow(() ->
                        new CitrusRuntimeException(String.format("Failed to resolve environment variable '%s'", propertyName))));
    }

    @Override
    public Parameters getParameters() {
        return new Parameters();
    }

    public static class Parameters implements ParameterizedFunction.FunctionParameters {
        private String propertyName;
        private String defaultValue;

        @Override
        public void configure(List<String> parameterList, TestContext context) {
            if (parameterList == null || parameterList.isEmpty()) {
                throw new InvalidFunctionUsageException("Function parameters must not be empty");
            }

            setPropertyName(parameterList.get(0));

            if (parameterList.size() > 1) {
                defaultValue = context.replaceDynamicContentInString(parameterList.get(1));
            }
        }

        public String getPropertyName() {
            return propertyName;
        }

        @SchemaProperty(position = 0, required = true, description = "The environment variable name.")
        public void setPropertyName(String propertyName) {
            this.propertyName = propertyName;
        }

        public String getDefaultValue() {
            return defaultValue;
        }

        @SchemaProperty(position = 1, description = "The default value when environment variable is not set.")
        public void setDefaultValue(String defaultValue) {
            this.defaultValue = defaultValue;
        }
    }
}
