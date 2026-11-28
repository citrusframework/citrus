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

package org.citrusframework.junit.jupiter.integration;

import org.citrusframework.annotations.CitrusTestSource;
import org.citrusframework.api.common.TestLoader;
import org.citrusframework.junit.jupiter.CitrusSupport;
import org.junit.jupiter.api.Test;

@CitrusSupport
public class XmlActionsIT {

    @Test
    @CitrusTestSource(type = TestLoader.XML, name = "EchoActionIT", packageName = "org.citrusframework.junit.jupiter.integration.actions")
    public void echoAction() {
    }

    @Test
    @CitrusTestSource(type = TestLoader.XML, name = "FailActionIT", packageName = "org.citrusframework.junit.jupiter.integration.actions")
    public void failAction() {
    }

    @Test
    @CitrusTestSource(type = TestLoader.XML, name = "CreateVariablesIT", packageName = "org.citrusframework.junit.jupiter.integration.actions")
    public void createVariables() {
    }

    @Test
    @CitrusTestSource(type = TestLoader.XML, name = "SimpleIT", packageName = "org.citrusframework.junit.jupiter.simple")
    public void simple() {
    }
}
