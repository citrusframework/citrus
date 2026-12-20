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

import org.citrusframework.api.yaml.SchemaType;
import org.citrusframework.context.TestContext;
import org.citrusframework.functions.NumberFunction;
import org.citrusframework.functions.parameter.NumberParameter;

import static java.lang.Double.parseDouble;
import static java.lang.Integer.parseInt;
import static java.lang.Math.abs;

/**
 * Function returning the absolute value of a decimal number.
 */
@SchemaType(description = "Returns the absolute value of a decimal number.")
public class AbsoluteFunction implements NumberFunction {

    @Override
    public String execute(NumberParameter parameter, TestContext context) {
        String param = parameter.getValue();
        if (param.contains(".")) {
            return String.valueOf(abs(parseDouble(param)));
        } else {
            return String.valueOf(abs((long) parseInt(param)));
        }
    }
}
